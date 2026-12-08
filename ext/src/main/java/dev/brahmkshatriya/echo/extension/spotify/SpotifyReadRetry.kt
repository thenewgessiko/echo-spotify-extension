package dev.brahmkshatriya.echo.extension.spotify

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.EOFException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Do not include URLs, headers, credentials or response bodies in HTTP errors. */
internal class SpotifyHttpFailure(val status: Int, val retryAfter: String?) :
    Exception("Spotify HTTP $status")

/** A bounded retry for known read operations only, never for writes or login. */
internal object SpotifyReadRetry {
    private const val MAX_WAIT_MS = 5_000L
    private const val DEFAULT_WAIT_MS = 1_000L
    private val graphReads = setOf(
        "profileAttributes", "accountAttributes", "browseAll", "browsePage",
        "searchDesktop", "searchArtists", "searchAlbums", "searchTracks", "searchUsers",
        "searchPlaylists", "searchFullEpisodes", "searchGenres",
        "fetchPlaylistWithGatedEntityRelations", "fetchPlaylistContentsWithGatedEntityRelations",
        "seoRecommendedPlaylist", "getAlbum", "queryAlbumTracks", "areEntitiesInLibrary",
        "canvas", "internalLinkRecommenderTrack", "getTrack", "home", "homeSection",
        "queryArtistOverview", "queryArtistDiscographyAll", "queryArtistDiscographyAlbums",
        "queryArtistDiscographySingles", "queryArtistDiscographyCompilations",
        "queryArtistAppearsOn", "queryArtistFeaturing", "queryArtistPlaylists",
        "queryArtistDiscoveredOn", "queryArtistRelated", "userTopContent", "libraryV3",
        "fetchEntitiesForRecentlyPlayed", "fetchLibraryTracks", "editablePlaylists"
    )

    fun graphRead(operation: String): Boolean = operation in graphReads
    fun clientRead(path: String): Boolean = listOf(
        "color-lyrics/v2/track/", "user-profile-view/v3/profile/", "recently-played/v3/user/"
    ).any { path.startsWith(it) }

    private fun headerDelay(value: String, now: Long): Long? {
        val raw = value.trim()
        if (raw.isEmpty()) return null
        if (raw.all { it in '0'..'9' }) {
            val seconds = raw.toLongOrNull() ?: return null
            if (seconds > MAX_WAIT_MS / 1000L) return null
            return (seconds * 1000L).coerceAtLeast(250L)
        }
        val parser = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("GMT")
        }
        val pos = java.text.ParsePosition(0)
        val date = parser.parse(raw, pos) ?: return null
        if (pos.index != raw.length) return null
        val wait = (date.time - now).coerceAtLeast(250L)
        return wait.takeIf { it <= MAX_WAIT_MS }
    }

    fun retryDelay(failure: Exception, now: Long = System.currentTimeMillis()): Long? = when (failure) {
        is SpotifyHttpFailure -> when (failure.status) {
            429 -> failure.retryAfter?.let { headerDelay(it, now) }
            500, 502, 503, 504 -> if (failure.retryAfter != null) headerDelay(failure.retryAfter, now) else DEFAULT_WAIT_MS
            else -> null
        }
        is SocketTimeoutException, is SocketException, is UnknownHostException, is EOFException -> DEFAULT_WAIT_MS
        else -> null
    }

    suspend fun <T> execute(
        enabled: Boolean,
        pause: suspend (Long) -> Unit = { delay(it) },
        onRetry: (Long) -> Unit = {},
        block: suspend () -> T
    ): T {
        currentCoroutineContext().ensureActive()
        try {
            return block()
        } catch (failure: Exception) {
            currentCoroutineContext().ensureActive()
            val wait = if (enabled) retryDelay(failure) else null
            if (wait == null) throw failure
            pause(wait)
            currentCoroutineContext().ensureActive()
            onRetry(wait)
            return block() // Exactly one additional attempt; never loops.
        }
    }
}

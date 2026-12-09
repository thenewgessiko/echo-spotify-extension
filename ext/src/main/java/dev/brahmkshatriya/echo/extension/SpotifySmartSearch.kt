package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.common.models.Album
import dev.brahmkshatriya.echo.common.models.Artist
import dev.brahmkshatriya.echo.common.models.EchoMediaItem
import dev.brahmkshatriya.echo.common.models.Playlist
import dev.brahmkshatriya.echo.common.models.Track
import java.text.Normalizer
import java.util.Locale

/** Local, page-scoped ranking. No network calls, query rewriting or cross-page state. */
internal object SpotifySmartSearch {
    private val separators = Regex("[^\\p{L}\\p{M}\\p{N}]+")
    private fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(separators, " ").trim()

    private fun score(query: String, title: String, artists: List<String>): Int {
        val name = normalize(title)
        if (query.isEmpty() || name.isEmpty()) return 0
        val names = artists.map(::normalize).filter { it.isNotEmpty() }
        val credits = (names + listOf(names.joinToString(" "))).filter { it.isNotEmpty() }
        if (credits.any { query == "$it $name" || query == "$name $it" }) return 2
        return if (query == name) 1 else 0
    }

    internal fun <T> rank(
        items: List<T>, query: String, prioritize: Boolean = true,
        id: (T) -> String, title: (T) -> String, artists: (T) -> List<String>,
    ): List<T> {
        if (query.isBlank()) return items
        val seen = HashSet<String>()
        val unique = items.filter { item ->
            val uri = id(item)
            // Never merge by title or artist: different releases can have identical names.
            !uri.startsWith("spotify:") || uri.substringAfterLast(':').isBlank() || seen.add(uri)
        }
        if (!prioritize) return unique
        val normalized = normalize(query)
        if (normalized.isEmpty()) return unique
        return unique.map { it to score(normalized, title(it), artists(it)) }
            .sortedByDescending { it.second }.map { it.first }
    }

    fun <T : EchoMediaItem> media(items: List<T>, query: String?, prioritize: Boolean = true): List<T> {
        if (query == null) return items
        return rank(items, query, prioritize, id = { it.id }, title = {
            when (it) {
                is Track -> it.title
                is Album -> it.title
                is Artist -> it.name
                is Playlist -> it.title
                else -> ""
            }
        }, artists = {
            when (it) {
                is Track -> it.artists.map { artist -> artist.name }
                is Album -> it.artists.map { artist -> artist.name }
                else -> emptyList()
            }
        })
    }
}

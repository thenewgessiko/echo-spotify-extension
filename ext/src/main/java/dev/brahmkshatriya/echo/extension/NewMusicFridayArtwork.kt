package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import dev.brahmkshatriya.echo.extension.spotify.models.Artwork
import dev.brahmkshatriya.echo.extension.spotify.models.Item
import dev.brahmkshatriya.echo.extension.spotify.models.Sections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI
import java.util.Locale

/** Browse artwork only; keep the local Friday category and playlist IDs unchanged. */
internal object NewMusicFridayArtwork {
    data class Card(val url: String, val color: String?)
    private val pageIds = setOf("new-releases-page", "new-releases")
    private val labels = setOf(
        "new releases", "nuove uscite", "nouveautés", "novedades", "neuerscheinungen",
        "novos lançamentos", "lançamentos", "новинки", "nowości", "yeni çıkanlar",
        "新着", "ニューリリース", "新发行", "新歌发行", "신곡", "최신 발매", "الإصدارات الجديدة"
    )
    private val hex = Regex("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")

    private fun knownPage(uri: String?): Boolean {
        val value = uri.orEmpty().trim().lowercase(Locale.ROOT)
        return pageIds.any { id ->
            value == "spotify:page:$id" || value == "spotify:genre:$id" ||
                value == "https://open.spotify.com/genre/$id"
        }
    }

    private fun officialUrl(value: String?): String? {
        if (value.isNullOrBlank() || value.length > 4096 || value.any { it.isISOControl() }) return null
        val uri = try { URI(value) } catch (_: Exception) { return null }
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (!uri.scheme.equals("https", true) || uri.userInfo != null || uri.port !in listOf(-1, 443)) return null
        return value.takeIf { host.endsWith(".scdn.co") || host.endsWith(".spotifycdn.com") || host.endsWith(".spotifycdn.net") }
    }

    private fun card(artwork: Artwork?, color: String?): Card? {
        val url = artwork?.sources.orEmpty()
            .sortedByDescending { it.width ?: it.height ?: 0L }
            .firstNotNullOfOrNull { officialUrl(it.url) } ?: return null
        return Card(url, color?.takeIf { hex.matches(it) })
    }

    fun find(sections: Sections): Card? {
        var byLabel: Card? = null
        for (section in sections.items.orEmpty()) {
            for (entry in section.sectionItems?.items.orEmpty()) {
                val matchedUri = knownPage(entry.uri) || knownPage(entry.content.uri)
                when (val item = entry.content.data) {
                    is Item.BrowseSectionContainer -> {
                        val representation = item.data?.cardRepresentation ?: continue
                        val matchLabel = representation.title?.transformedLabel?.trim()?.lowercase(Locale.ROOT) in labels
                        if (!matchedUri && !matchLabel) continue
                        val candidate = card(representation.artwork, representation.backgroundColor?.hex) ?: continue
                        if (matchedUri) return candidate
                        if (byLabel == null) byLabel = candidate
                    }
                    is Item.BrowseClientFeature -> {
                        if (!matchedUri && !knownPage(item.featureUri)) continue
                        card(item.artwork, item.backgroundColor?.hex)?.let { return it }
                    }
                    else -> Unit
                }
            }
        }
        return byLabel
    }

    // Propagate external cancellation. A slow or failed optional artwork/preview read
    // must not make the entire Home/category unavailable.
    suspend fun <T> optionalRead(timeoutMs: Long, load: suspend () -> T?): T? = try {
        withTimeoutOrNull(timeoutMs) { load() }
    } catch (failure: CancellationException) {
        throw failure
    } catch (_: Exception) {
        null
    }

    suspend fun resolve(
        cache: SpotifyMetadataCache,
        locale: Locale = Locale.getDefault(),
        load: suspend () -> Sections,
    ): Card? {
        val key = SpotifyMetadataCache.Key("Friday category artwork", locale.toLanguageTag(), "browse:new-releases")
        val lookup = cache.lookup(key)
        lookup.bytes?.let { bytes ->
            val parts = bytes.toString(Charsets.UTF_8).split('\n', limit = 2)
            if (parts.size == 2) {
                officialUrl(parts[0])?.let { return Card(it, parts[1].takeIf(hex::matches)) }
            }
            cache.discard(lookup.ticket)
        }
        val result = optionalRead(4_500L) { find(load()) } ?: return null
        // The existing session cache invalidates tickets when account/library changes.
        cache.put(lookup.ticket, "${result.url}\n${result.color.orEmpty()}".toByteArray(Charsets.UTF_8), 120_000L)
        return result
    }
}

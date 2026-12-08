package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import dev.brahmkshatriya.echo.extension.spotify.models.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class SpotifyFridayArtworkTest {
    private fun entry(uri: String, title: String, url: String?, color: String? = "#123456") = Sections.ItemsItem(
        content = Item.Wrapper(data = Item.BrowseSectionContainer(
            typename = "BrowseSectionContainer",
            data = CardData(cardRepresentation = CardRepresentation(
                artwork = url?.let { Artwork(sources = listOf(Source(width = 300L, url = it))) },
                backgroundColor = BackgroundColor(hex = color), title = Title(transformedLabel = title)
            ))
        )), uri = uri
    )
    private fun sections(vararg items: Sections.ItemsItem) = Sections(items = listOf(Sections.SectionItem(
        sectionItems = Sections.Items(items = items.toList())
    )))
    private val url = "https://i.scdn.co/image/test-fixture"

    @Test fun exactOfficialPageWinsOverLabelFallback() {
        val art = NewMusicFridayArtwork.find(sections(
            entry("spotify:page:opaque", "New Releases", "https://i.scdn.co/image/other"),
            entry("spotify:page:new-releases-page", "Localized category", url)
        ))
        assertEquals(NewMusicFridayArtwork.Card(url, "#123456"), art)
    }

    @Test fun localizedExactLabelAndMissingArtwork() {
        assertEquals(url, NewMusicFridayArtwork.find(sections(entry("opaque", "Nuove uscite", url)))?.url)
        assertNull(NewMusicFridayArtwork.find(sections(entry("opaque", "New releases for you", url))))
        assertNull(NewMusicFridayArtwork.find(sections(entry("spotify:page:new-releases", "New Releases", null))))
    }

    @Test fun rejectsUnexpectedImageHostAndInvalidColor() {
        assertNull(NewMusicFridayArtwork.find(sections(entry("opaque", "New Releases", "https://scdn.co.example.org/image"))))
        assertNull(NewMusicFridayArtwork.find(sections(entry("opaque", "New Releases", "http://i.scdn.co/image"))))
        assertNull(NewMusicFridayArtwork.find(sections(entry("opaque", "New Releases", "https://user@i.scdn.co/image"))))
        assertEquals(NewMusicFridayArtwork.Card(url, null), NewMusicFridayArtwork.find(sections(entry("opaque", "New Releases", url, "invalid"))))
    }

    @Test fun artworkCacheExpiresAndIsolatesSessionAndLanguage() = runTest {
        var time = 0L
        var calls = 0
        val cache = SpotifyMetadataCache(now = { time })
        suspend fun read(locale: Locale) = NewMusicFridayArtwork.resolve(cache, locale) {
            calls++
            sections(entry("spotify:page:new-releases-page", "New Releases", url))
        }
        assertNotNull(read(Locale.ITALY)); assertNotNull(read(Locale.ITALY)); assertEquals(1, calls)
        assertNotNull(read(Locale.ENGLISH)); assertEquals(2, calls)
        time = 120_000L
        assertNotNull(read(Locale.ITALY)); assertEquals(3, calls)
        cache.invalidate(resetStats = true)
        assertNotNull(read(Locale.ITALY)); assertEquals(4, calls)
    }

    @Test fun optionalReadTimeoutFailureAndCancellation() = runTest {
        assertNull(NewMusicFridayArtwork.optionalRead<String>(100L) { delay(101L); "late" })
        assertNull(NewMusicFridayArtwork.optionalRead<String>(100L) { error("offline") })
        assertEquals("ok", NewMusicFridayArtwork.optionalRead(100L) { "ok" })
        try {
            NewMusicFridayArtwork.optionalRead<String>(100L) { throw CancellationException("cancel") }
            fail("Cancellation must propagate")
        } catch (_: CancellationException) { }
    }

    @Test fun failedOrMissingArtworkIsNotCached() = runTest {
        val cache = SpotifyMetadataCache()
        assertNull(NewMusicFridayArtwork.resolve(cache) { error("offline") })
        assertNull(NewMusicFridayArtwork.resolve(cache) { sections() })
        assertEquals(0, cache.stats().entries)
        assertNotNull(NewMusicFridayArtwork.resolve(cache) { sections(entry("opaque", "New Releases", url)) })
        assertEquals(1, cache.stats().entries)
    }
}

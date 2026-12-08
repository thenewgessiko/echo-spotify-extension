package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.Json
import dev.brahmkshatriya.echo.extension.spotify.models.Item
import dev.brahmkshatriya.echo.extension.spotify.models.Sections
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class SpotifyHomeCustomizationTest {
    private fun entry(item: Item, id: String) = Sections.ItemsItem(Item.Wrapper(data = item), id)
    private val track = entry(Item.Track("Track", name = "Podcast music"), "spotify:track:music")
    private val album = entry(Item.Album("Album", name = "Audiobook music"), "spotify:album:music")
    private val podcast = entry(Item.Podcast("Podcast"), "spotify:show:podcast")
    private val episode = entry(Item.Episode("Episode"), "spotify:episode:podcast")
    private val book = entry(Item.Audiobook("Audiobook"), "spotify:audiobook:book")
    private val chapter = entry(Item.Chapter("Chapter"), "spotify:chapter:book")
    private val unknown = entry(Item.Unknown("FutureType"), "spotify:unknown:fixture")
    private val mixed = listOf(track, podcast, album, book, episode, chapter, unknown)

    @Test fun defaultsAreUnchanged() {
        val policy = HomeContentFilter()
        assertFalse(policy.active)
        assertSame(mixed, policy.visibleItems(mixed))
        assertTrue(policy.allowsChip("podcasts", "Podcasts"))
        assertFalse(policy.hideSection("HomeGenericSectionData", Sections.Items(listOf(podcast))))
    }

    @Test fun independentTogglesAndMusicOrder() {
        assertEquals(listOf(track, album, book, chapter, unknown), HomeContentFilter(true, false).visibleItems(mixed))
        assertEquals(listOf(track, podcast, album, episode, unknown), HomeContentFilter(false, true).visibleItems(mixed))
        assertEquals(listOf(track, album, unknown), HomeContentFilter(true, true).visibleItems(mixed))
        assertTrue(HomeContentFilter(true, true).allows(null))
    }

    @Test fun hideOnlyFullyFilteredKnownSections() {
        val policy = HomeContentFilter(true, true)
        val spoken = Sections.Items(listOf(podcast, chapter), totalCount = 2L)
        assertTrue(policy.hideSection("HomeGenericSectionData", spoken))
        assertFalse(policy.hideSection("HomeGenericSectionData", spoken.copy(totalCount = 20L)))
        assertFalse(policy.hideSection("HomeGenericSectionData", Sections.Items(mixed)))
        assertFalse(policy.hideSection("FutureSectionData", spoken))
        assertFalse(policy.hideSection("HomeGenericSectionData", Sections.Items(emptyList())))
    }

    @Test fun facetLabelsDoNotChangeIdsOrHideUnrelatedNames() {
        val policy = HomeContentFilter(true, true)
        assertFalse(policy.allowsChip("opaque-id", "Audiolibri", Locale.ITALY))
        assertFalse(policy.allowsChip("PODCASTS", null, Locale.ITALY))
        assertTrue(policy.allowsChip("opaque-music", "Music podcasts mix", Locale.ITALY))
        assertTrue(policy.allowsChip("music", "Musica", Locale.ITALY))
        assertTrue(HomeContentFilter(true, false).allowsChip("audiobooks", "Audiobooks"))
    }

    @Test fun decoderStillAcceptsFutureItemsAndPromotions() {
        val json = Json()
        val future = json.decode<Item.Wrapper>("""{"data":{"__typename":"FutureFixtureType","payload":true}}""").data
        val promotion = json.decode<Item.Wrapper>("""{"data":{"__typename":"PromotionDefaultNative","target":{}}}""").data
        val policy = HomeContentFilter(true, true)
        assertTrue(future is Item.Unknown)
        assertTrue(promotion is Item.PromotionDefaultNative)
        assertTrue(policy.allows(future))
        assertTrue(policy.allows(promotion)) // Existing converter continues to discard it.
    }

    @Test fun settingsAreLocalized() {
        assertEquals("Nascondi podcast dalla Home", Localization.text("Hide podcasts from Home", Locale.ITALY))
        assertEquals("Nascondi audiolibri dalla Home", Localization.text("Hide audiobooks from Home", Locale.ITALY))
        for (tag in listOf("it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar")) {
            for (key in listOf("Hide podcasts from Home", "Hide audiobooks from Home", "Hide podcast shows and episodes only in Home", "Hide audiobooks and chapters only in Home")) {
                assertNotEquals(key, Localization.text(key, Locale.forLanguageTag(tag)))
            }
        }
    }
}

package dev.brahmkshatriya.echo.extension

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class SpotifyAdvancedHomeTest {
    @Test fun defaultsPreserveSectionsAndCards() = runBlocking {
        val policy = HomePresentation()
        assertFalse(policy.hideSection("HomeGenericSectionData", "Recently played"))
        assertFalse(policy.hideSection("HomeGenericSectionData", "Recommended for you"))
        assertEquals(listOf("Friday", "Radar"), policy.weeklyCards({ "Friday" }, { "Radar" }))
    }

    @Test fun weeklyCardsAreIndependentAndLazy() = runBlocking {
        var friday = 0
        var radar = 0
        suspend fun cards(policy: HomePresentation) = policy.weeklyCards({ friday++; "Friday" }, { radar++; "Radar" })
        assertEquals(listOf("Friday"), cards(HomePresentation(showRadar = false)))
        assertEquals(1, friday)
        assertEquals(0, radar)
        assertEquals(listOf("Radar"), cards(HomePresentation(showFriday = false)))
        assertEquals(1, friday)
        assertEquals(1, radar)
        assertTrue(cards(HomePresentation(showFriday = false, showRadar = false)).isEmpty())
        assertEquals(1, friday)
        assertEquals(1, radar)
    }

    @Test fun unavailableRadarDoesNotRemoveFriday() = runBlocking {
        assertEquals(listOf("Friday"), HomePresentation().weeklyCards({ "Friday" }, { null }))
        assertTrue(HomePresentation(showFriday = false).weeklyCards({ "Friday" }, { null }).isEmpty())
    }

    @Test fun recommendationsAreFilteredAndRecentSectionsAreUnchanged() {
        val recommended = HomePresentation(hideRecommended = true)
        for (type in listOf("HomeGenericSectionData", "HomeSpotlightSectionData", "HomeShortsSectionData")) {
            assertTrue(recommended.hideSection(type, "Consigliati per te"))
            assertFalse(recommended.hideSection(type, "Ascoltati di recente"))
        }
        assertFalse(HomeContentFilter(presentation = recommended).hideSection("HomeGenericSectionData", null, "Recently played"))
    }

    @Test fun ambiguousAndUnknownSectionsStayVisible() {
        val policy = HomePresentation(hideRecommended = true)
        for (title in listOf(null, "", "More recommendations for you", "Recently played jazz mix", "Made for you", "New Music Friday")) {
            assertFalse(policy.hideSection("HomeGenericSectionData", title))
        }
        assertFalse(policy.hideSection("FutureSectionData", "Recently played"))
        assertFalse(policy.hideSection("BrowseGridSectionData", "Recommended for you"))
        assertFalse(policy.hideSection("HomeGenericSectionData", "  RECENTLY   PLAYED  "))
    }

    @Test fun allTwelveTranslationsAndEnglishFallbackAreAvailable() {
        val keys = listOf("General", "Home customization", "Developer", "Show New Music Friday", "Show regional and global new releases in Music", "Show Release Radar", "Show your personal new releases in Music", "Clear metadata cache", "Clear cached metadata and cache counters without signing out", "Hide recommendations from Home", "Hide recognized recommendation sections in Home")
        val policy = HomePresentation(hideRecommended = true)
        for (tag in listOf("it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar")) {
            val locale = Locale.forLanguageTag(tag)
            keys.forEach { assertTrue(HomeCustomizationLabels.text(it, locale).isNotBlank()) }
            assertNotEquals("Home customization", HomeCustomizationLabels.text("Home customization", locale))
            assertNotEquals("Clear metadata cache", HomeCustomizationLabels.text("Clear metadata cache", locale))
            assertFalse(policy.hideSection("HomeGenericSectionData", "Recently played"))
            assertTrue(policy.hideSection("HomeGenericSectionData", HomeCustomizationLabels.text("Recommended for you", locale)))
        }
        assertEquals("Show Release Radar", HomeCustomizationLabels.text("Show Release Radar", Locale.ENGLISH))
        assertEquals("Developer", HomeCustomizationLabels.text("Developer", Locale.forLanguageTag("sv")))
    }
}

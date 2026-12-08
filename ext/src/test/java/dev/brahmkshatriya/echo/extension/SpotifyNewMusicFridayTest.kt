package dev.brahmkshatriya.echo.extension

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class SpotifyNewMusicFridayTest {
    @Test fun musicFacetOnly() {
        assertTrue(NewMusicFriday.isMusicFacet("music", null, Locale.ITALY))
        assertTrue(NewMusicFriday.isMusicFacet("opaque-facet", "Musica", Locale.ITALY))
        assertTrue(NewMusicFriday.isMusicFacet("opaque-facet", "Music", Locale.ITALY))
        assertFalse(NewMusicFriday.isMusicFacet("", "Music", Locale.ITALY))
        assertFalse(NewMusicFriday.isMusicFacet(null, "Music", Locale.ITALY))
        assertFalse(NewMusicFriday.isMusicFacet("podcasts", "Podcast", Locale.ITALY))
        assertFalse(NewMusicFriday.isMusicFacet("audiobooks", "Audiolibri", Locale.ITALY))
        assertFalse(NewMusicFriday.isMusicFacet("opaque", "Music for you", Locale.ENGLISH))
        assertFalse(NewMusicFriday.isMusicFacet("opaque", "Tutto", Locale.ITALY))
    }

    @Test fun musicFacetSupportsAllExistingLanguages() {
        for (language in listOf("en", "it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar")) {
            val locale = Locale.forLanguageTag(language)
            assertTrue(language, NewMusicFriday.isMusicFacet("opaque-facet", Localization.text("Music", locale), locale))
        }
    }

    @Test fun mixedHostAndSpotifyLocalesAndAlternateScripts() {
        val languages = listOf("en", "it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar")
        for (host in languages) for (server in languages) {
            val label = Localization.text("Music", Locale.forLanguageTag(server))
            assertTrue("$host/$server: $label", NewMusicFriday.isMusicFacet("opaque-facet", label, Locale.forLanguageTag(host)))
        }
        for (label in listOf("音樂", "ミュージック", "음악", "موسيقى", "MÜZİK", "Ｍｕｓｉｃ", "Muziek", "\u200fالموسيقى")) {
            assertTrue(label, NewMusicFriday.isMusicFacet("opaque-facet", label, Locale.ITALY))
        }
        for (label in listOf("Podcast", "Podcasts", "Audiobooks", "Tutto", "Music for you", "New Music Friday", "", "播客")) {
            assertFalse(label, NewMusicFriday.isMusicFacet("opaque-facet", label, Locale.ITALY))
        }
        assertFalse(NewMusicFriday.isMusicFacet("", "音樂", Locale.ITALY))
    }

    @Test fun stableOfficialPlaylistUrisAndOrder() {
        assertEquals(listOf("spotify:playlist:37i9dQZF1DWVKDF4ycOESi", "spotify:playlist:37i9dQZF1DX4JAvHpjipBk"), NewMusicFriday.playlists.map { it.uri })
        assertEquals(listOf("New Music Friday Italia", "New Music Friday"), NewMusicFriday.playlists.map { it.title })
        assertEquals(2, NewMusicFriday.playlists.map { it.uri }.distinct().size)
        assertTrue(NewMusicFriday.playlists.all { NewMusicFriday.isPlaylist(it.uri) })
        assertFalse(NewMusicFriday.isPlaylist("spotify:playlist:unrelated"))
        assertFalse(NewMusicFriday.isPlaylist(NewMusicFriday.CATEGORY_ID))
        assertFalse(NewMusicFriday.CATEGORY_ID.startsWith("spotify:"))
    }

    @Test fun categoryTitleIsLocalizedWithEnglishFallback() {
        assertEquals("Nuove uscite del venerdì", Localization.text("Friday new releases", Locale.ITALY))
        assertEquals("Friday new releases", Localization.text("Friday new releases", Locale.ENGLISH))
        assertEquals("Friday new releases", Localization.text("Friday new releases", Locale.forLanguageTag("sv")))
        for (language in listOf("it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar")) {
            val title = Localization.text("Friday new releases", Locale.forLanguageTag(language))
            assertTrue(language, title.isNotBlank() && title != "Friday new releases")
        }
    }
}

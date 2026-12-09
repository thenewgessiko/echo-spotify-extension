package dev.brahmkshatriya.echo.extension

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class SpotifyLocalizationTest {
    @Test fun italianLabelsAndFormatting() {
        val it = Locale.ITALY
        assertEquals("Tutto", Localization.text("All", it))
        assertEquals("Ritaglia copertine", Localization.text("Crop Covers", it))
        assertEquals("Con TheNewGessiko", Localization.featuring("TheNewGessiko", it))
        assertEquals("Playlist pubbliche totali: 7", Localization.publicPlaylistCount(7, it))
        assertEquals("Brani", Localization.label("TRACKS", it))
        assertEquals("Custom filter", Localization.label("Custom filter", it))
    }

    @Test fun allSupportedLanguagesHaveLocalizedLabels() {
        val expected = mapOf("it" to "Tutto", "fr" to "Tout", "es" to "Todo", "de" to "Alle", "pt" to "Tudo", "ru" to "Все", "pl" to "Wszystko", "tr" to "Tümü", "ja" to "すべて", "zh" to "全部", "ko" to "전체", "ar" to "الكل")
        expected.forEach { (tag, label) ->
            assertEquals(label, Localization.text("All", Locale.forLanguageTag(tag)))
            assertEquals(tag, Localization.apiLocale(Locale.forLanguageTag(tag)))
        }
    }

    @Test fun englishAndUnsupportedLanguageFallback() {
        assertEquals("Crop Covers", Localization.text("Crop Covers", Locale.ENGLISH))
        val unsupported = Locale.forLanguageTag("sv-SE")
        assertEquals("Crop Covers", Localization.text("Crop Covers", unsupported))
        assertEquals("en", Localization.apiLocale(unsupported))
        assertEquals("en", Localization.acceptLanguage(unsupported))
        assertEquals("Unknown key", Localization.text("Unknown key", Locale.ITALY))
    }

    @Test fun navigationAndAuthenticationRequestsKeepOriginalLanguage() {
        val locale = Locale.ITALY
        assertNull(Localization.graphLanguage("libraryV3", locale))
        assertNull(Localization.graphLanguage("editablePlaylists", locale))
        assertNull(Localization.graphLanguage("unknownOperation", locale))
        assertNull(Localization.graphLanguage("home", Locale.ENGLISH))
        assertEquals("it-IT,it;q=0.9,en;q=0.8", Localization.graphLanguage("home", locale))
    }

    @Test fun languageHeaders() {
        assertEquals("it-IT,it;q=0.9,en;q=0.8", Localization.acceptLanguage(Locale.ITALY))
        assertEquals("pt-BR,pt;q=0.9,en;q=0.8", Localization.acceptLanguage(Locale.forLanguageTag("pt-BR")))
        assertEquals("en-US,en;q=0.9", Localization.acceptLanguage(Locale.US))
    }
}

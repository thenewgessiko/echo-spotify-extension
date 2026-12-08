package dev.brahmkshatriya.echo.extension

import java.text.Normalizer
import java.util.Locale

/** Local navigation only. Never send the synthetic category ID to Spotify. */
internal object NewMusicFriday {
    const val CATEGORY_ID = "thenewgessiko:spotify:new_music_friday"

    data class EditorialPlaylist(val uri: String, val title: String)

    // Official Spotify editorial playlists. Current previews load inside the
    // Friday category; tracks still load only when a playlist is opened.
    val playlists = listOf(
        EditorialPlaylist("spotify:playlist:37i9dQZF1DWVKDF4ycOESi", "New Music Friday Italia"),
        EditorialPlaylist("spotify:playlist:37i9dQZF1DX4JAvHpjipBk", "New Music Friday"),
    )

    fun isPlaylist(uri: String): Boolean = playlists.any { it.uri == uri }

    // Spotify's returned label need not match the host or JVM's current locale.
    // Compare exact Music labels across every supported locale, not substrings.
    internal fun normalizeLabel(value: String?): String =
        Normalizer.normalize(value.orEmpty(), Normalizer.Form.NFKC)
            .filterNot { it.category == CharCategory.FORMAT }
            .trim().lowercase(Locale.ROOT).replace("\u0307", "")

    private val musicLabels = (
        listOf("en", "it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar")
            .map { Localization.text("Music", Locale.forLanguageTag(it)) } +
            // Alternate scripts/spellings; exact labels only.
            listOf("音樂", "ミュージック", "음악", "موسيقى", "Musica", "Muzik", "Muziek",
                "Musik", "Musiikki", "Musikk", "Hudba", "Zene", "Muzică", "Μουσική",
                "Музика", "מוזיקה", "เพลง", "Nhạc", "संगीत")
        ).map(::normalizeLabel).toSet()

    fun isMusicFacet(id: String?, label: String?, locale: Locale = Locale.getDefault()): Boolean {
        if (id.isNullOrBlank()) return false // Never inject into All or the default feed.
        return normalizeLabel(id) == "music" || normalizeLabel(label) in musicLabels ||
            normalizeLabel(label) == normalizeLabel(Localization.text("Music", locale))
    }
}

package dev.brahmkshatriya.echo.extension

import java.util.Locale

/** Local navigation only. Never send the synthetic category ID to Spotify. */
internal object NewMusicFriday {
    const val CATEGORY_ID = "thenewgessiko:spotify:new_music_friday"

    data class EditorialPlaylist(val uri: String, val title: String)

    // Only the generic official fallback is fixed. Regional and personalized
    // playlist IDs come from the account's own Spotify responses.
    val playlists = listOf(EditorialPlaylist(NewMusicFridayDiscovery.GLOBAL, "New Music Friday"))

    fun isPlaylist(uri: String): Boolean = playlists.any { it.uri == uri }

    fun isMusicFacet(id: String?, label: String?, locale: Locale = Locale.getDefault()): Boolean {
        if (id.isNullOrBlank()) return false // Never inject into All or the default feed.
        fun normalize(value: String?) = value.orEmpty().trim().lowercase(Locale.ROOT)
        return normalize(id) == "music" || normalize(label) in setOf(
            "music", normalize(Localization.text("Music", locale))
        )
    }
}

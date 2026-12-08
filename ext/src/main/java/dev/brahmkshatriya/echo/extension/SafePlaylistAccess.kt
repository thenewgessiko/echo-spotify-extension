package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.models.Item

/** Conservative, local ownership check. No mutation or new API request. */
internal object SafePlaylistAccess {
    private const val USER_PREFIX = "spotify:user:"

    fun canEdit(accountUri: String?, owner: Item.User?): Boolean {
        if (accountUri == null || !accountUri.startsWith(USER_PREFIX) || owner == null) return false
        val account = accountUri.removePrefix(USER_PREFIX)
        if (account.isBlank() || account.equals("spotify", ignoreCase = true) || account.any { it.isWhitespace() || it == ':' }) return false
        // The URI is the authoritative owner identifier when present. Do not compare display names.
        owner.uri?.takeIf { it.isNotBlank() }?.let { return it == accountUri }
        // Older read responses sometimes omit URI. Compare explicit identifiers only.
        owner.username?.takeIf { it.isNotBlank() }?.let { return it == account }
        return owner.id == account
    }
}

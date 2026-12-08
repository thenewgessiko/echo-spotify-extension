package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.models.Item
import org.junit.Assert.*
import org.junit.Test

class SpotifySafePlaylistAccessTest {
    private val account = "spotify:user:alice"
    private fun owner(uri: String? = null, username: String? = null, id: String? = null, name: String? = null) =
        Item.User(typename = "User", uri = uri, username = username, id = id, name = name)

    @Test fun ownedPlaylistIsEditable() {
        assertTrue(SafePlaylistAccess.canEdit(account, owner(uri = account)))
        assertTrue(SafePlaylistAccess.canEdit(account, owner(username = "alice")))
        assertTrue(SafePlaylistAccess.canEdit(account, owner(id = "alice")))
    }

    @Test fun authoritativeUriTakesPrecedenceOverOtherFields() {
        assertFalse(SafePlaylistAccess.canEdit(account, owner(uri = "spotify:user:bob", username = "alice", id = "alice")))
        assertFalse(SafePlaylistAccess.canEdit(account, owner(username = "bob", id = "alice")))
    }

    @Test fun nonOwnedAndUnknownAreReadOnly() {
        assertFalse(SafePlaylistAccess.canEdit(account, owner(uri = "spotify:user:spotify")))
        assertFalse(SafePlaylistAccess.canEdit(account, owner(uri = "spotify:user:bob")))
        assertFalse(SafePlaylistAccess.canEdit(account, owner(name = "alice")))
        assertFalse(SafePlaylistAccess.canEdit(account, null))
    }

    @Test fun noAccountOrInvalidAccountIsReadOnly() {
        for (invalid in listOf(null, "", "alice", "spotify:user:", "spotify:user: ", "spotify:user:spotify")) {
            assertFalse(SafePlaylistAccess.canEdit(invalid, owner(uri = invalid, username = "alice")))
        }
    }

    @Test fun switchingAccountDoesNotKeepOldOwnership() {
        val playlistOwner = owner(uri = account)
        assertTrue(SafePlaylistAccess.canEdit(account, playlistOwner))
        assertFalse(SafePlaylistAccess.canEdit("spotify:user:bob", playlistOwner))
    }
}

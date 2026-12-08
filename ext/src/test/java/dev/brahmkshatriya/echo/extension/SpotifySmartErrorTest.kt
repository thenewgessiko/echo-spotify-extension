package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyHttpFailure
import dev.brahmkshatriya.echo.extension.spotify.SpotifyReadRetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException

class SpotifySmartErrorTest {
    @Test fun onlyKnownReadsCanRetry() {
        listOf("home", "searchTracks", "libraryV3", "getAlbum").forEach { assertTrue(SpotifyReadRetry.graphRead(it)) }
        listOf("addToPlaylist", "removeFromPlaylist", "moveItemsInPlaylist", "addToLibrary", "removeFromLibrary", "followUsers", "unfollowUsers", "futureOperation").forEach { assertFalse(SpotifyReadRetry.graphRead(it)) }
        assertTrue(SpotifyReadRetry.clientRead("color-lyrics/v2/track/123"))
        assertFalse(SpotifyReadRetry.clientRead("storage-resolve/v2/files/audio/123"))
        assertFalse(SpotifyReadRetry.clientRead("inspiredby-mix/v2/seed_to_playlist/123"))
    }

    @Test fun retryPolicyRespectsServerAndAuthentication() {
        assertEquals(2_000L, SpotifyReadRetry.retryDelay(SpotifyHttpFailure(429, "2")))
        assertEquals(250L, SpotifyReadRetry.retryDelay(SpotifyHttpFailure(429, "0")))
        assertNull(SpotifyReadRetry.retryDelay(SpotifyHttpFailure(429, "60")))
        assertNull(SpotifyReadRetry.retryDelay(SpotifyHttpFailure(429, null)))
        assertNull(SpotifyReadRetry.retryDelay(SpotifyHttpFailure(429, "invalid")))
        assertEquals(2_000L, SpotifyReadRetry.retryDelay(SpotifyHttpFailure(429, "Thu, 01 Jan 1970 00:00:02 GMT"), 0))
        assertNull(SpotifyReadRetry.retryDelay(SpotifyHttpFailure(503, "20")))
        for (code in listOf(401, 403, 404, 400)) assertNull(SpotifyReadRetry.retryDelay(SpotifyHttpFailure(code, null)))
        for (code in listOf(500, 502, 503, 504)) assertEquals(1_000L, SpotifyReadRetry.retryDelay(SpotifyHttpFailure(code, null)))
        assertEquals(1_000L, SpotifyReadRetry.retryDelay(SocketTimeoutException()))
        assertNull(SpotifyReadRetry.retryDelay(SSLHandshakeException("invalid cert")))
    }

    @Test fun successfulRetryReturnsResult() = runBlocking {
        var calls = 0
        val waits = mutableListOf<Long>()
        val result = SpotifyReadRetry.execute(true, { waits.add(it) }) {
            if (++calls == 1) throw SpotifyHttpFailure(503, null)
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(2, calls)
        assertEquals(listOf(1_000L), waits)
    }

    @Test fun retryIsBoundedAndWritesAreNotRepeated() = runBlocking {
        for (enabled in listOf(true, false)) {
            var calls = 0
            try {
                SpotifyReadRetry.execute(enabled, {}) {
                    calls++
                    throw SocketTimeoutException("timeout")
                }
                fail("Expected error")
            } catch (_: SocketTimeoutException) {
                assertEquals(if (enabled) 2 else 1, calls)
            }
        }
    }

    @Test fun cancellationAndNonTransientFailuresPropagate() = runBlocking {
        for (failure in listOf(CancellationException("cancel"), IllegalStateException("decode"), SpotifyHttpFailure(401, null))) {
            var calls = 0
            try {
                SpotifyReadRetry.execute(true, { fail("Must not delay") }) {
                    calls++
                    throw failure
                }
                fail("Expected error")
            } catch (actual: Exception) {
                assertSame(failure, actual)
                assertEquals(1, calls)
            }
        }
    }
}

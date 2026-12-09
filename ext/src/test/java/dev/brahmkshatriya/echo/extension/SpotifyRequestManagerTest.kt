package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import dev.brahmkshatriya.echo.extension.spotify.SpotifyRequestManager
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class SpotifyRequestManagerTest {
    private fun ticket(request: String = "a", locale: String = "it-IT", generation: Long = 0L) =
        SpotifyMetadataCache.Ticket(SpotifyMetadataCache.Key("getAlbum", locale, request), generation)

    @Test fun identicalConcurrentReadsShareOnlyOneCall() = runBlocking {
        val m = SpotifyRequestManager<String>()
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val leader = async(start = CoroutineStart.UNDISPATCHED) { m.share(ticket()) { calls++; release.await(); "ok" } }
        val follower = async(start = CoroutineStart.UNDISPATCHED) { m.share(ticket()) { calls++; "wrong" } }
        assertEquals(1, calls)
        assertEquals(1L, m.joinedReads())
        release.complete(Unit)
        assertEquals("ok", leader.await())
        assertEquals("ok", follower.await())
        assertEquals("fresh", m.share(ticket()) { calls++; "fresh" })
        assertEquals(2, calls)
    }

    @Test fun requestLocaleAndCacheGenerationAreIsolated() = runBlocking {
        val m = SpotifyRequestManager<String>()
        val release = CompletableDeferred<Unit>()
        val leader = async(start = CoroutineStart.UNDISPATCHED) { m.share(ticket()) { release.await(); "original" } }
        assertEquals("different", m.share(ticket(request = "b")) { "different" })
        assertEquals("english", m.share(ticket(locale = "en-US")) { "english" })
        assertEquals("new generation", m.share(ticket(generation = 1L)) { "new generation" })
        assertEquals(0L, m.joinedReads())
        release.complete(Unit)
        assertEquals("original", leader.await())
    }

    @Test fun ordinaryFailureIsSharedAndNotRetried() = runBlocking {
        val m = SpotifyRequestManager<String>()
        val release = CompletableDeferred<Unit>()
        val failure = IllegalStateException("test")
        var calls = 0
        val leader = async(start = CoroutineStart.UNDISPATCHED) { runCatching { m.share(ticket()) { calls++; release.await(); throw failure } } }
        val follower = async(start = CoroutineStart.UNDISPATCHED) { runCatching { m.share(ticket()) { calls++; "unexpected" } } }
        release.complete(Unit)
        assertSame(failure, leader.await().exceptionOrNull())
        assertSame(failure, follower.await().exceptionOrNull())
        assertEquals(1, calls)
        assertEquals("next", m.share(ticket()) { "next" })
    }

    @Test fun cancellingFollowerDoesNotCancelOwner() = runBlocking {
        val m = SpotifyRequestManager<String>()
        val release = CompletableDeferred<Unit>()
        val leader = async(start = CoroutineStart.UNDISPATCHED) { m.share(ticket()) { release.await(); "ok" } }
        val follower = async(start = CoroutineStart.UNDISPATCHED) { m.share(ticket()) { error("unexpected") } }
        follower.cancelAndJoin()
        assertTrue(leader.isActive)
        release.complete(Unit)
        assertEquals("ok", leader.await())
    }

    @Test fun cancellingOwnerLetsActiveFollowerContinue() = runBlocking {
        val m = SpotifyRequestManager<String>()
        var calls = 0
        val leader = async(start = CoroutineStart.UNDISPATCHED) { m.share(ticket()) { calls++; awaitCancellation() } }
        val follower = async(start = CoroutineStart.UNDISPATCHED) { m.share(ticket()) { calls++; "replacement" } }
        leader.cancelAndJoin()
        assertEquals("replacement", follower.await())
        assertEquals(2, calls)
    }

    @Test fun sessionInvalidationNeverReusesOldResponse() = runBlocking {
        val m = SpotifyRequestManager<String>()
        val release = CompletableDeferred<Unit>()
        val leader = async(start = CoroutineStart.UNDISPATCHED) { runCatching { m.share(ticket()) { release.await(); "old" } } }
        val follower = async(start = CoroutineStart.UNDISPATCHED) { runCatching { m.share(ticket()) { error("unexpected") } } }
        m.invalidateSession()
        assertTrue(follower.await().exceptionOrNull() is CancellationException)
        assertEquals("new", m.share(ticket(generation = 1L)) { "new" })
        release.complete(Unit)
        assertTrue(leader.await().exceptionOrNull() is CancellationException)
        assertEquals(0L, m.joinedReads())
    }

    @Test fun fullManagerDoesNotBlockDifferentReads() = runBlocking {
        val m = SpotifyRequestManager<String>(maxInFlight = 1)
        val release = CompletableDeferred<Unit>()
        val leader = async(start = CoroutineStart.UNDISPATCHED) { m.share(ticket()) { release.await(); "ok" } }
        assertEquals("direct", m.share(ticket(request = "b")) { "direct" })
        release.complete(Unit)
        assertEquals("ok", leader.await())
    }
}

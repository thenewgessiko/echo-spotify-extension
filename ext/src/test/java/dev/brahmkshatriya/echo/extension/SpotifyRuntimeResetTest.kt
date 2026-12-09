package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyAuthBackoff
import dev.brahmkshatriya.echo.extension.spotify.SpotifyAuthenticationUnavailable
import dev.brahmkshatriya.echo.extension.spotify.SpotifyDiagnostics
import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.Locale

class SpotifyRuntimeResetTest {
    private suspend fun expectUnavailable(cooling: Boolean, block: suspend () -> Unit) {
        try { block(); fail("Expected authentication failure") }
        catch (e: SpotifyAuthenticationUnavailable) { assertEquals(cooling, e.coolingDown); assertNull(e.cause) }
    }

    @Test fun firstIoFailureResetsOnlyOnceUntilRealRecovery() = runBlocking {
        var time = 0L
        var calls = 0
        var resets = 0
        val guard = SpotifyAuthBackoff { time }
        suspend fun attempt() { guard.acquire(onRuntimeReset = { resets++ }) { calls++; throw IOException("private") } }
        expectUnavailable(false) { attempt() }
        assertEquals(1, calls); assertEquals(1, resets); assertEquals(15_000L, guard.remainingMs())
        repeat(30) { expectUnavailable(true) { attempt() } }
        assertEquals(1, calls); assertEquals(1, resets)
        time = 15_000L
        expectUnavailable(false) { attempt() }
        assertEquals(30_000L, guard.remainingMs()); assertEquals(1, resets)
        time = 45_000L
        expectUnavailable(false) { attempt() }
        assertEquals(60_000L, guard.remainingMs()); assertEquals(1, resets)
        time = 105_000L
        assertEquals("ok", guard.acquire(onRuntimeReset = { resets++ }) { "ok" })
        assertEquals(0L, guard.remainingMs())
        expectUnavailable(false) { attempt() }
        assertEquals(2, resets); assertEquals(15_000L, guard.remainingMs())
    }

    @Test fun explicitErrorsAndCancellationDoNotTriggerOrRearmReset() = runBlocking {
        var time = 0L
        var resets = 0
        val guard = SpotifyAuthBackoff { time }
        val reset = { resets++; Unit }
        val denied = IllegalStateException("session invalid")
        suspend fun explicitFailure() {
            try { guard.acquire(onRuntimeReset = reset) { throw denied }; fail("Expected denial") }
            catch (e: IllegalStateException) { assertSame(denied, e) }
        }
        explicitFailure()
        try { guard.acquire(onRuntimeReset = reset) { throw CancellationException() }; fail("Expected cancellation") }
        catch (_: CancellationException) { }
        assertEquals(0, resets)
        expectUnavailable(false) { guard.acquire(onRuntimeReset = reset) { throw IOException() } }
        time = 15_000L
        explicitFailure()
        expectUnavailable(false) { guard.acquire(onRuntimeReset = reset) { throw IOException() } }
        assertEquals(1, resets); assertEquals(30_000L, guard.remainingMs())
    }

    @Test fun staleSessionCannotResetNewSession() = runBlocking {
        val guard = SpotifyAuthBackoff { 0L }
        var resets = 0
        try {
            guard.acquire(onRuntimeReset = { resets++ }) { guard.reset(); throw IOException() }
            fail("Expected session change")
        } catch (_: CancellationException) { }
        assertEquals(0, resets); assertEquals(0L, guard.remainingMs())
        assertEquals("current", guard.acquire { "current" })
    }

    @Test fun cacheInvalidationRejectsOldWritesAndKeepsStats() = runBlocking {
        val guard = SpotifyAuthBackoff { 0L }
        val cache = SpotifyMetadataCache(now = { 0L })
        val key = SpotifyMetadataCache.Key("getAlbum", "it-IT", "album")
        val old = cache.lookup(key).ticket
        cache.put(old, byteArrayOf(1), 300_000L)
        assertNotNull(cache.lookup(key).bytes)
        expectUnavailable(false) {
            guard.acquire(onRuntimeReset = { cache.invalidate() }) { throw IOException() }
        }
        cache.put(old, byteArrayOf(2), 300_000L)
        assertEquals(0, cache.stats().entries)
        assertEquals(1L, cache.stats().hits)
        assertNull(cache.lookup(key).bytes)
    }

    @Test fun reportDistinguishesResetFailureCooldownAndRecovery() = runBlocking {
        var time = 0L
        val diagnostics = SpotifyDiagnostics(now = { time }) { true }
        val guard = SpotifyAuthBackoff { time }
        suspend fun attempt() { guard.acquire(diagnostics, onRuntimeReset = {}) { throw IOException("secret-marker") } }
        expectUnavailable(false) { attempt() }
        expectUnavailable(true) { attempt() }
        time = 15_000L
        expectUnavailable(false) { attempt() }
        time = 45_000L
        assertEquals("ok", guard.acquire(diagnostics, onRuntimeReset = {}) { "ok" })
        val report = diagnostics.report(Locale.ENGLISH, true)
        for (line in listOf("Runtime resets triggered: 1", "Runtime resets completed: 1", "Runtime reset errors: 0", "Authentication failures after reset: 1", "Authentication recoveries after reset: 1", "Authentication cooldown blocks: 1", "Authentication guard I/O failures: 2", "Authentication recoveries: 1")) assertTrue(line, report.contains(line))
        assertFalse(report.contains("secret-marker"))
    }

    @Test fun localResetExceptionDoesNotRetryOrClearCooldown() = runBlocking {
        var time = 0L
        var resets = 0
        val diagnostics = SpotifyDiagnostics(now = { time }) { true }
        val guard = SpotifyAuthBackoff { time }
        suspend fun attempt() {
            guard.acquire(diagnostics, onRuntimeReset = { resets++; error("private-state") }) { throw IOException() }
        }
        expectUnavailable(false) { attempt() }
        assertEquals(15_000L, guard.remainingMs())
        time = 15_000L
        expectUnavailable(false) { attempt() }
        assertEquals(1, resets)
        val report = diagnostics.report(Locale.ENGLISH, true)
        assertTrue(report.contains("Runtime reset errors: 1"))
        assertTrue(report.contains("Runtime resets completed: 0"))
        assertFalse(report.contains("private-state"))
    }
}

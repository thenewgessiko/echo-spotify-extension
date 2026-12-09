package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyAuthBackoff
import dev.brahmkshatriya.echo.extension.spotify.SpotifyAuthenticationUnavailable
import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class SpotifyCacheAuthTest {
    @Test fun cooldownIsBoundedAndNeverRetriesAutomatically() = runBlocking {
        var time = 0L
        var calls = 0
        val guard = SpotifyAuthBackoff { time }
        suspend fun failRead(cooling: Boolean) {
            try {
                guard.acquire<String> { calls++; throw IOException("private remote response") }
                fail("Expected failure")
            } catch (error: SpotifyAuthenticationUnavailable) {
                assertEquals(cooling, error.coolingDown)
                assertFalse(error.message.orEmpty().contains("private"))
                assertNull(error.cause)
            }
        }
        failRead(false)
        repeat(40) { failRead(true) }
        assertEquals(1, calls)
        time = 14_999L
        failRead(true)
        time = 15_000L
        failRead(false)
        time = 44_999L
        failRead(true)
        time = 45_000L
        failRead(false)
        time = 104_999L
        failRead(true)
        time = 105_000L
        failRead(false)
        time = 164_999L
        failRead(true)
        time = 165_000L
        assertEquals("ok", guard.acquire { calls++; "ok" })
        assertEquals(5, calls)
        failRead(false)
        time += 15_000L
        assertEquals("ok", guard.acquire { "ok" })
    }

    @Test fun sessionResetReleasesCooldownAndRejectsOldCompletion() = runBlocking {
        val guard = SpotifyAuthBackoff { 0L }
        try { guard.acquire<String> { throw IOException() }; fail("Expected I/O failure") }
        catch (_: SpotifyAuthenticationUnavailable) { }
        guard.reset()
        assertEquals("new", guard.acquire { "new" })
        try { guard.acquire { guard.reset(); "old" }; fail("Expected session change") }
        catch (_: CancellationException) { }
        assertEquals("current", guard.acquire { "current" })
    }

    @Test fun cancellationAndExplicitErrorsAreNotRetriedOrThrottled() = runBlocking {
        val guard = SpotifyAuthBackoff { 0L }
        val denied = IllegalStateException("session invalid")
        try { guard.acquire<String> { throw denied }; fail("Expected explicit error") }
        catch (e: IllegalStateException) { assertSame(denied, e) }
        try { guard.acquire<String> { throw CancellationException() }; fail("Expected cancellation") }
        catch (_: CancellationException) { }
        assertEquals("ok", guard.acquire { "ok" })
    }

    @Test fun cacheTtlCapsByOperationAndRespectsShorterTtl() {
        var time = 0L
        val cache = SpotifyMetadataCache(now = { time })
        val album = SpotifyMetadataCache.Key("getAlbum", "it-IT", "album")
        val artist = SpotifyMetadataCache.Key("queryArtistOverview", "it-IT", "artist")
        val track = SpotifyMetadataCache.Key("getTrack", "it-IT", "track")
        val ext = SpotifyMetadataCache.Key("Extended metadata", "it-IT", "track")
        for (key in listOf(album, artist, track)) cache.put(cache.lookup(key).ticket, byteArrayOf(1), Long.MAX_VALUE)
        cache.put(cache.lookup(ext).ticket, byteArrayOf(2), 1_000L)
        time = 999L; assertNotNull(cache.lookup(ext).bytes)
        time = 1_000L; assertNull(cache.lookup(ext).bytes)
        time = 179_999L; assertNotNull(cache.lookup(track).bytes)
        time = 180_000L; assertNull(cache.lookup(track).bytes)
        assertNotNull(cache.lookup(album).bytes)
        time = 300_000L; assertNull(cache.lookup(album).bytes); assertNull(cache.lookup(artist).bytes)
    }

    @Test fun manualClearRejectsOldWritesAndPreservesMemoryBounds() {
        val cache = SpotifyMetadataCache(maxEntries = 2, maxBytes = 4, maxEntryBytes = 3)
        fun key(id: String) = SpotifyMetadataCache.Key("getAlbum", "it-IT", id)
        val old = cache.lookup(key("a")).ticket
        cache.put(old, byteArrayOf(1,2), 300_000L)
        cache.invalidate(resetStats = true)
        cache.put(old, byteArrayOf(9), 300_000L)
        assertEquals(SpotifyMetadataCache.Stats(0,0,0,0,0), cache.stats())
        for (id in listOf("a", "b", "c")) cache.put(cache.lookup(key(id)).ticket, byteArrayOf(1,2), 300_000L)
        assertEquals(2, cache.stats().entries)
        assertEquals(4, cache.stats().bytes)
        assertNull(cache.lookup(key("a")).bytes)
    }
}

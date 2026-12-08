package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import org.junit.Assert.*
import org.junit.Test

class SpotifyMetadataCacheTest {
    private val id = "1234567890123456789012"
    private fun key(uri: String = id, locale: String = "it-IT") = SpotifyMetadataCache.Key("getAlbum", locale, uri)

    @Test fun onlyKnownMetadataReadsAreEligible() {
        assertTrue(SpotifyMetadataCache.supports("getAlbum", "spotify:album:$id"))
        assertTrue(SpotifyMetadataCache.supports("queryArtistOverview", "spotify:artist:$id"))
        assertTrue(SpotifyMetadataCache.supports("getTrack", "spotify:track:$id"))
        assertTrue(SpotifyMetadataCache.supports("Extended metadata", "spotify:track:$id"))
        for (op in listOf("home", "libraryV3", "areEntitiesInLibrary", "canvas", "addToLibrary", "storageResolve", "queryAlbumTracks", "futureOperation")) {
            assertFalse(SpotifyMetadataCache.supports(op, "spotify:track:$id"))
        }
        assertFalse(SpotifyMetadataCache.supports("getAlbum", "spotify:track:$id"))
        assertFalse(SpotifyMetadataCache.supports("getTrack", "spotify:track:bad"))
    }

    @Test fun hitMissAndExpiryAreDeterministic() {
        var time = 0L
        val cache = SpotifyMetadataCache(now = { time })
        val ticket = cache.lookup(key()).ticket
        cache.put(ticket, byteArrayOf(1,2), 1000)
        time = 999
        assertArrayEquals(byteArrayOf(1,2), cache.lookup(key()).bytes)
        time = 1000
        assertNull(cache.lookup(key()).bytes)
        assertEquals(SpotifyMetadataCache.Stats(1, 2, 0, 0, 0), cache.stats())
    }

    @Test fun accountAndMutationInvalidationRejectOldInFlightWrites() {
        val cache = SpotifyMetadataCache()
        val old = cache.lookup(key()).ticket
        cache.put(old, byteArrayOf(1), 1000)
        cache.invalidate()
        cache.put(old, byteArrayOf(2), 1000)
        assertNull(cache.lookup(key()).bytes)
        assertEquals(2L, cache.stats().misses)
        cache.invalidate(resetStats = true)
        assertEquals(SpotifyMetadataCache.Stats(0,0,0,0,0), cache.stats())
        cache.put(old, byteArrayOf(3), 1000)
        assertEquals(0, cache.stats().entries)
    }

    @Test fun languageAndRequestKeysAreIsolated() {
        val cache = SpotifyMetadataCache()
        cache.put(cache.lookup(key()).ticket, byteArrayOf(1), 1000)
        assertNull(cache.lookup(key(locale = "en-US")).bytes)
        assertNull(cache.lookup(key(uri = "other")).bytes)
        assertArrayEquals(byteArrayOf(1), cache.lookup(key()).bytes)
    }

    @Test fun lruAndByteBudgetAreEnforced() {
        val cache = SpotifyMetadataCache(maxEntries = 2, maxBytes = 4, maxEntryBytes = 3)
        val a = key("a"); val b = key("b"); val c = key("c")
        cache.put(cache.lookup(a).ticket, byteArrayOf(1,2), 1000)
        cache.put(cache.lookup(b).ticket, byteArrayOf(3,4), 1000)
        cache.lookup(a)
        cache.put(cache.lookup(c).ticket, byteArrayOf(5,6), 1000)
        assertNull(cache.lookup(b).bytes)
        assertNotNull(cache.lookup(a).bytes)
        assertNotNull(cache.lookup(c).bytes)
        cache.put(cache.lookup(b).ticket, byteArrayOf(1,2,3,4), 1000)
        assertEquals(2, cache.stats().entries)
        assertEquals(4, cache.stats().bytes)
        assertEquals(1L, cache.stats().evictions)
    }

    @Test fun emptyExpiredDiscardedAndOversizeValuesDoNotPersist() {
        val cache = SpotifyMetadataCache(maxBytes = 3, maxEntryBytes = 2)
        val ticket = cache.lookup(key()).ticket
        cache.put(ticket, byteArrayOf(), 1000)
        cache.put(ticket, byteArrayOf(1), 0)
        cache.put(ticket, byteArrayOf(1,2,3), 1000)
        assertEquals(0, cache.stats().entries)
        val bytes = byteArrayOf(1,2)
        cache.put(ticket, bytes, 1000)
        bytes[0] = 9
        cache.lookup(key()).bytes!![0] = 8
        assertArrayEquals(byteArrayOf(1,2), cache.lookup(key()).bytes)
        cache.discard(ticket)
        assertEquals(0, cache.stats().entries)
    }
}

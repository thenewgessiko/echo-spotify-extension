package dev.brahmkshatriya.echo.extension.spotify

/** Session-local, bounded LRU. Never holds a lock across network I/O. */
internal class SpotifyMetadataCache(
    private val now: () -> Long = { System.nanoTime() / 1_000_000L },
    private val maxEntries: Int = 64,
    private val maxBytes: Int = 4 * 1024 * 1024,
    private val maxEntryBytes: Int = 512 * 1024,
) {
    data class Key(val operation: String, val locale: String, val request: String)
    data class Ticket(val key: Key, val generation: Long)
    data class Lookup(val ticket: Ticket, val bytes: ByteArray?)
    data class Stats(val hits: Long, val misses: Long, val entries: Int, val bytes: Int, val evictions: Long)
    private data class Entry(val bytes: ByteArray, val inserted: Long, val ttl: Long)
    private val entries = LinkedHashMap<Key, Entry>(16, 0.75f, true)
    private var generation = 0L
    private var totalBytes = 0
    private var hits = 0L
    private var misses = 0L
    private var evictions = 0L

    init { require(maxEntries > 0 && maxBytes > 0 && maxEntryBytes > 0) }

    private fun pruneExpired() {
        val time = now()
        val it = entries.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next().value
            if (time - entry.inserted >= entry.ttl || time < entry.inserted) {
                totalBytes -= entry.bytes.size
                it.remove()
            }
        }
    }

    @Synchronized fun lookup(key: Key): Lookup {
        pruneExpired()
        val value = entries[key]
        if (value == null) misses++ else hits++
        return Lookup(Ticket(key, generation), value?.bytes?.copyOf())
    }

    @Synchronized fun put(ticket: Ticket, bytes: ByteArray, ttlMs: Long) {
        if (ticket.generation != generation || bytes.isEmpty() || ttlMs <= 0 ||
            bytes.size > maxEntryBytes || bytes.size > maxBytes) return
        pruneExpired()
        entries.remove(ticket.key)?.let { totalBytes -= it.bytes.size }
        while (entries.size >= maxEntries || totalBytes > maxBytes - bytes.size) {
            val it = entries.entries.iterator()
            val oldest = it.next()
            totalBytes -= oldest.value.bytes.size
            it.remove()
            evictions++
        }
        entries[ticket.key] = Entry(bytes.copyOf(), now(), ttlMs.coerceAtMost(ttlLimitMs(ticket.key.operation)))
        totalBytes += bytes.size
    }

    @Synchronized fun discard(ticket: Ticket) {
        if (ticket.generation != generation) return
        entries.remove(ticket.key)?.let { totalBytes -= it.bytes.size }
    }

    /** In-flight reads from an older generation cannot repopulate invalidated entries. */
    @Synchronized fun invalidate(resetStats: Boolean = false) {
        generation++
        entries.clear()
        totalBytes = 0
        if (resetStats) { hits = 0; misses = 0; evictions = 0 }
    }

    @Synchronized fun stats(): Stats {
        pruneExpired()
        return Stats(hits, misses, entries.size, totalBytes, evictions)
    }

    companion object {
        fun ttlLimitMs(operation: String): Long = when (operation) {
            "getAlbum", "queryArtistOverview" -> 300_000L
            "getTrack" -> 180_000L
            "Extended metadata" -> 120_000L
            else -> 120_000L
        }

        private val id = Regex("[A-Za-z0-9]{22}")
        fun supports(operation: String, uri: String): Boolean {
            val type = when (operation) {
                "getAlbum" -> "album"
                "queryArtistOverview" -> "artist"
                "getTrack", "Extended metadata" -> "track"
                else -> return false
            }
            val prefix = "spotify:$type:"
            return uri.startsWith(prefix) && id.matches(uri.removePrefix(prefix))
        }
    }
}

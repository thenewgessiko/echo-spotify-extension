package dev.brahmkshatriya.echo.extension.spotify

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Shares only in-flight, identical metadata reads. No worker scope, cache, or extra retries. */
internal class SpotifyRequestManager<V>(private val maxInFlight: Int = 32) {
    private class Entry<V> {
        val result = CompletableDeferred<Result<V>>()
    }

    private val lock = Any()
    private val pending = HashMap<SpotifyMetadataCache.Ticket, Entry<V>>()
    private var session = 0L
    private var joins = 0L

    init { require(maxInFlight > 0) }

    fun joinedReads(): Long = synchronized(lock) { joins }

    /** New account/cookie must never join old work; wake any waiting subscribers. */
    fun invalidateSession() {
        val old = synchronized(lock) {
            session++
            joins = 0L
            pending.values.toList().also { pending.clear() }
        }
        old.forEach { it.result.complete(Result.failure(CancellationException("Metadata session changed"))) }
    }

    private fun checkSession(expected: Long) {
        if (session != expected) throw CancellationException("Metadata session changed")
    }

    private fun finish(key: SpotifyMetadataCache.Ticket, entry: Entry<V>, result: Result<V>, expectedSession: Long? = null) {
        synchronized(lock) {
            if (expectedSession != null) checkSession(expectedSession)
            if (pending[key] === entry) pending.remove(key)
        }
        entry.result.complete(result)
    }

    suspend fun share(key: SpotifyMetadataCache.Ticket, block: suspend () -> V): V {
        val expectedSession = synchronized(lock) { session }
        while (true) {
            currentCoroutineContext().ensureActive()
            val (entry, leader) = synchronized(lock) {
                checkSession(expectedSession)
                val existing = pending[key]
                when {
                    existing != null -> { joins++; existing to false }
                    pending.size >= maxInFlight -> null to true
                    else -> Entry<V>().also { pending[key] = it } to true
                }
            }
            // Bound bookkeeping, not the existing network concurrency. No queued workers.
            if (entry == null) {
                val value = block()
                currentCoroutineContext().ensureActive()
                synchronized(lock) { checkSession(expectedSession) }
                return value
            }
            if (leader) {
                try {
                    val value = block()
                    currentCoroutineContext().ensureActive()
                    finish(key, entry, Result.success(value), expectedSession)
                    return value
                } catch (failure: Throwable) {
                    finish(key, entry, Result.failure(failure))
                    throw failure
                }
            }
            val result = entry.result.await()
            currentCoroutineContext().ensureActive()
            synchronized(lock) { checkSession(expectedSession) }
            // A cancelled owner must not cancel unrelated callers. An active subscriber
            // can become the new owner; normal HTTP/decode failures are NOT retried here.
            if (result.exceptionOrNull() is CancellationException) continue
            return result.getOrThrow()
        }
    }
}

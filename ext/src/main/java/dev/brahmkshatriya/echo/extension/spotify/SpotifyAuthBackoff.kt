package dev.brahmkshatriya.echo.extension.spotify

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException

/** Sanitized failure, never contains tokens, remote bodies, URLs or credentials. */
internal class SpotifyAuthenticationUnavailable(val coolingDown: Boolean) : IOException(
    if (coolingDown) "Spotify authentication temporarily unavailable (cooldown)"
    else "Spotify authentication temporarily unavailable"
)

/** Called inside the existing web-token mutex. No automatic retries or new auth methods. */
internal class SpotifyAuthBackoff(private val now: () -> Long = { System.nanoTime() / 1_000_000L }) {
    private var generation = 0L
    private var failures = 0
    private var blockedUntil: Long? = null

    @Synchronized fun reset() {
        generation++
        failures = 0
        blockedUntil = null
    }

    @Synchronized private fun begin(): Long {
        val until = blockedUntil
        if (until != null && now() < until) throw SpotifyAuthenticationUnavailable(true)
        return generation
    }

    @Synchronized private fun finish(ticket: Long, failed: Boolean) {
        if (ticket != generation) throw CancellationException("Authentication session changed")
        if (failed) {
            failures = (failures + 1).coerceAtMost(3)
            blockedUntil = now() + when (failures) { 1 -> 15_000L; 2 -> 30_000L; else -> 60_000L }
        } else {
            failures = 0
            blockedUntil = null
        }
    }

    suspend fun <T> acquire(block: suspend () -> T): T {
        currentCoroutineContext().ensureActive()
        val ticket = begin()
        val value = try {
            block()
        } catch (failure: IOException) {
            currentCoroutineContext().ensureActive()
            finish(ticket, true)
            throw SpotifyAuthenticationUnavailable(false)
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            // Preserve explicit unauthorized and other non-I/O failures. No retry.
            finish(ticket, false)
            throw failure
        }
        currentCoroutineContext().ensureActive()
        finish(ticket, false)
        return value
    }
}

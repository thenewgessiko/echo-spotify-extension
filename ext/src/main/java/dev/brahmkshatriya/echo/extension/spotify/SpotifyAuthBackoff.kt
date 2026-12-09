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
    private var runtimeResetAttempted = false
    private var runtimeResetCompleted = false

    @Synchronized fun reset() {
        generation++
        failures = 0
        blockedUntil = null
        runtimeResetAttempted = false
        runtimeResetCompleted = false
    }

    @Synchronized private fun begin(): Long {
        val until = blockedUntil
        if (until != null && now() < until) throw SpotifyAuthenticationUnavailable(true)
        return generation
    }

    @Synchronized fun remainingMs(): Long = (blockedUntil?.let { it - now() } ?: 0L).coerceAtLeast(0)

    @Synchronized private fun checkGeneration(ticket: Long) {
        if (ticket != generation) throw CancellationException("Authentication session changed")
    }

    // Called with the web-token mutex held. The callback is strictly local, non-suspending
    // and does not reset this guard, change the account, or make a network request.
    @Synchronized private fun fail(
        ticket: Long,
        diagnosticTicket: Long?,
        diagnostics: SpotifyDiagnostics?,
        failure: IOException,
        onRuntimeReset: (() -> Unit)?,
    ) {
        checkGeneration(ticket)
        failures = (failures + 1).coerceAtMost(3)
        blockedUntil = now() + when (failures) { 1 -> 15_000L; 2 -> 30_000L; else -> 60_000L }
        diagnostics?.authFailure(diagnosticTicket, failure)
        if (runtimeResetCompleted) diagnostics?.authFailureAfterRuntimeReset(diagnosticTicket)
        if (!runtimeResetAttempted && onRuntimeReset != null) {
            runtimeResetAttempted = true
            diagnostics?.runtimeResetStarted(diagnosticTicket)
            try {
                onRuntimeReset()
                runtimeResetCompleted = true
                diagnostics?.runtimeResetFinished(diagnosticTicket, true)
            } catch (cancelled: CancellationException) {
                diagnostics?.runtimeResetFinished(diagnosticTicket, false)
                throw cancelled
            } catch (_: Exception) {
                // Preserve the original sanitized failure and the already established cooldown.
                diagnostics?.runtimeResetFinished(diagnosticTicket, false)
            }
        }
    }

    @Synchronized private fun succeed(ticket: Long, diagnostics: SpotifyDiagnostics?, diagnosticTicket: Long?) {
        checkGeneration(ticket)
        if (failures > 0) {
            diagnostics?.authRecovered(diagnosticTicket)
            if (runtimeResetCompleted) diagnostics?.authRecoveredAfterRuntimeReset(diagnosticTicket)
        }
        failures = 0
        blockedUntil = null
        runtimeResetAttempted = false
        runtimeResetCompleted = false
    }

    suspend fun <T> acquire(
        diagnostics: SpotifyDiagnostics? = null,
        onRuntimeReset: (() -> Unit)? = null,
        block: suspend () -> T,
    ): T {
        currentCoroutineContext().ensureActive()
        val diagnosticTicket = diagnostics?.begin()
        val ticket = try {
            begin()
        } catch (failure: SpotifyAuthenticationUnavailable) {
            diagnostics?.authBlocked(diagnosticTicket)
            throw failure
        }
        val value = try {
            block()
        } catch (failure: IOException) {
            currentCoroutineContext().ensureActive()
            fail(ticket, diagnosticTicket, diagnostics, failure, onRuntimeReset)
            throw SpotifyAuthenticationUnavailable(false)
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            // Explicit authorization and other non-I/O failures are not recovery events.
            // Keep the existing episode; only a successful token acquisition ends it.
            checkGeneration(ticket)
            throw failure
        }
        currentCoroutineContext().ensureActive()
        succeed(ticket, diagnostics, diagnosticTicket)
        return value
    }
}

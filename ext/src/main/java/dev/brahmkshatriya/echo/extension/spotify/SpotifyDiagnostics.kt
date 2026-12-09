package dev.brahmkshatriya.echo.extension.spotify

import kotlinx.coroutines.CancellationException
import java.io.EOFException
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.ArrayDeque
import java.util.Locale
import javax.net.ssl.SSLException

/** Opt-in, bounded, in-memory diagnostics. Never store request or exception text. */
internal class SpotifyDiagnostics(
    private val now: () -> Long = { System.nanoTime() / 1_000_000L },
    private val enabled: () -> Boolean,
) {
    private companion object { const val MAX_EVENTS = 200 }
    private val events = ArrayDeque<String>()
    private var successes = 0L
    private var failures = 0L
    private var retries = 0L
    private var generation = 0L
    private var startedAt: Long? = null
    private var authFailures = 0L
    private var authBlocks = 0L
    private var authRecoveries = 0L
    private var firstAuthFailure: String? = null
    private var lastAuthFailure: String? = null
    private var lastAuthRecoverySeconds: Long? = null
    private var runtimeResetsTriggered = 0L
    private var runtimeResetsCompleted = 0L
    private var runtimeResetErrors = 0L
    private var authFailuresAfterReset = 0L
    private var authRecoveriesAfterReset = 0L
    private var lastRuntimeReset: String? = null

    @Synchronized fun clear() {
        events.clear()
        successes = 0
        failures = 0
        retries = 0
        startedAt = null
        authFailures = 0
        authBlocks = 0
        authRecoveries = 0
        firstAuthFailure = null
        lastAuthFailure = null
        lastAuthRecoverySeconds = null
        runtimeResetsTriggered = 0
        runtimeResetsCompleted = 0
        runtimeResetErrors = 0
        authFailuresAfterReset = 0
        authRecoveriesAfterReset = 0
        lastRuntimeReset = null
        generation++
    }

    private fun active(): Boolean = runCatching { enabled() }.getOrDefault(false)

    @Synchronized fun begin(): Long? {
        if (!active()) { clear(); return null }
        if (startedAt == null) startedAt = now()
        return generation
    }

    private fun elapsedSeconds(): Long = ((now() - (startedAt ?: now())).coerceAtLeast(0)) / 1000L

    // Called at the authentication guard, not at every wrapping API operation.
    // Store only allowlisted categories, never raw exception messages or causes.
    @Synchronized fun authFailure(ticket: Long?, failure: IOException) {
        if (!active()) { clear(); return }
        if (ticket == null || ticket != generation) return
        val safe = "${category(failure)} at +${elapsedSeconds()}s"
        authFailures++
        if (firstAuthFailure == null) firstAuthFailure = safe
        lastAuthFailure = safe
    }

    @Synchronized fun authBlocked(ticket: Long?) {
        if (!active()) { clear(); return }
        if (ticket == null || ticket != generation) return
        authBlocks++
    }

    @Synchronized fun authRecovered(ticket: Long?) {
        if (!active()) { clear(); return }
        if (ticket == null || ticket != generation) return
        authRecoveries++
        lastAuthRecoverySeconds = elapsedSeconds()
    }

    @Synchronized fun runtimeResetStarted(ticket: Long?) {
        if (!active()) { clear(); return }
        if (ticket == null || ticket != generation) return
        runtimeResetsTriggered++
        lastRuntimeReset = "started at +${elapsedSeconds()}s"
    }

    @Synchronized fun runtimeResetFinished(ticket: Long?, completed: Boolean) {
        if (!active()) { clear(); return }
        if (ticket == null || ticket != generation) return
        if (completed) runtimeResetsCompleted++ else runtimeResetErrors++
        lastRuntimeReset = "${if (completed) "completed" else "failed"} at +${elapsedSeconds()}s"
    }

    @Synchronized fun authFailureAfterRuntimeReset(ticket: Long?) {
        if (!active()) { clear(); return }
        if (ticket == null || ticket != generation) return
        authFailuresAfterReset++
    }

    @Synchronized fun authRecoveredAfterRuntimeReset(ticket: Long?) {
        if (!active()) { clear(); return }
        if (ticket == null || ticket != generation) return
        authRecoveriesAfterReset++
    }

    private fun safeOperation(operation: String): String = when {
        SpotifyReadRetry.graphRead(operation) -> operation
        operation in setOf("followUsers", "unfollowUsers", "addToLibrary", "removeFromLibrary", "moveItemsInPlaylist", "removeFromPlaylist", "addToPlaylist", "Client read", "Client write", "Extended metadata", "Playlist follow", "HTTP metadata", "GraphQL decode", "Client decode") -> operation
        else -> "Other operation"
    }

    private fun category(failure: Exception): String = when (failure) {
        is SpotifyAuthenticationUnavailable -> if (failure.coolingDown) "Authentication cooldown" else "Authentication temporarily unavailable"
        is SpotifyHttpFailure -> "HTTP ${failure.status}"
        is SocketTimeoutException -> "Timeout"
        is UnknownHostException -> "DNS error"
        is SSLException -> "TLS error"
        is SocketException, is EOFException -> "Connection interrupted"
        is IOException -> "I/O failure (unspecified)"
        else -> "Request failed"
    }

    @Synchronized private fun record(ticket: Long?, operation: String, kind: String, detail: String) {
        if (!active()) { clear(); return }
        if (ticket == null || ticket != generation) return
        when (kind) {
            "OK" -> successes++
            "ERROR" -> failures++
            "RETRY" -> retries++
        }
        events.addLast("[$kind] ${safeOperation(operation)} | $detail")
        while (events.size > MAX_EVENTS) events.removeFirst()
    }

    fun success(ticket: Long?, operation: String, elapsedMs: Long) = record(ticket, operation, "OK", "${elapsedMs.coerceAtLeast(0)} ms")
    fun failure(ticket: Long?, operation: String, failure: Exception) {
        if (failure !is CancellationException) record(ticket, operation, "ERROR", category(failure))
    }
    fun retry(ticket: Long?, operation: String, wait: Long) = record(ticket, operation, "RETRY", "Wait ${wait.coerceIn(0, 5000)} ms")
    fun decodeFailure(ticket: Long?, operation: String) = record(ticket, operation, "ERROR", "JSON decode failed")
    fun graphFailure(ticket: Long?, operation: String) = record(ticket, operation, "ERROR", "GraphQL response error")

    suspend fun <T> observe(operation: String, block: suspend (Long?) -> T): T {
        val ticket = begin()
        val start = System.nanoTime()
        return try {
            block(ticket).also { success(ticket, operation, (System.nanoTime() - start) / 1_000_000) }
        } catch (failure: Exception) {
            this.failure(ticket, operation, failure)
            throw failure
        }
    }

    @Synchronized fun report(
        language: Locale,
        signedIn: Boolean,
        cache: SpotifyMetadataCache.Stats? = null,
        sharedReadJoins: Long? = null,
        cooldownRemainingMs: Long? = null,
    ): String {
        if (!active()) { clear(); return "" }
        if (startedAt == null) startedAt = now()
        return buildString {
            appendLine("Spotify Diagnostic Report")
            appendLine("Diagnostics schema: 2")
            appendLine("Session seconds: ${elapsedSeconds()}")
            appendLine("Provider: metadata only")
            appendLine("Locale: ${language.toLanguageTag()}")
            appendLine("Session: ${if (signedIn) "signed in" else "guest"}")
            appendLine("Successful requests: $successes")
            appendLine("Errors: $failures")
            appendLine("Retries: $retries")
            appendLine("Authentication guard I/O failures: $authFailures")
            appendLine("Authentication cooldown blocks: $authBlocks")
            appendLine("Authentication recoveries: $authRecoveries")
            appendLine("Smart Runtime Reset: enabled")
            appendLine("Runtime resets triggered: $runtimeResetsTriggered")
            appendLine("Runtime resets completed: $runtimeResetsCompleted")
            appendLine("Runtime reset errors: $runtimeResetErrors")
            appendLine("Authentication recoveries after reset: $authRecoveriesAfterReset")
            appendLine("Authentication failures after reset: $authFailuresAfterReset")
            appendLine("Last runtime reset: ${lastRuntimeReset ?: "none"}")
            if (cooldownRemainingMs != null) appendLine("Authentication cooldown remaining: ${cooldownRemainingMs.coerceAtLeast(0)} ms")
            appendLine("First authentication failure: ${firstAuthFailure ?: "none"}")
            appendLine("Last authentication failure: ${lastAuthFailure ?: "none"}")
            appendLine("Last authentication recovery: ${lastAuthRecoverySeconds?.let { "+${it}s" } ?: "none"}")
            if (cache != null) {
                appendLine("Cache hits: ${cache.hits}")
                appendLine("Cache misses: ${cache.misses}")
                val lookups = cache.hits.toDouble() + cache.misses.toDouble()
                val hitRate = if (lookups > 0) String.format(Locale.ROOT, "%.1f%%", 100.0 * cache.hits / lookups) else "n/a"
                appendLine("Cache hit rate: $hitRate")
                appendLine("Cache entries: ${cache.entries}/64")
                appendLine("Cache payload: ${cache.bytes} bytes")
                appendLine("Cache evictions: ${cache.evictions}")
            }
            if (sharedReadJoins != null) appendLine("Shared read joins: ${sharedReadJoins.coerceAtLeast(0)}")
            appendLine("Recent events (${events.size}/$MAX_EVENTS):")
            append(events.joinToString("\n").ifBlank { "No events yet. Browse Spotify and reopen settings." })
        }
    }
}

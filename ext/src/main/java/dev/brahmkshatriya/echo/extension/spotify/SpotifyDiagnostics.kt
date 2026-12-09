package dev.brahmkshatriya.echo.extension.spotify

import kotlinx.coroutines.CancellationException
import java.io.EOFException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.ArrayDeque
import javax.net.ssl.SSLException

/** Opt-in, bounded, in-memory diagnostics. Never store request or exception text. */
internal class SpotifyDiagnostics(private val enabled: () -> Boolean) {
    private val events = ArrayDeque<String>()
    private var successes = 0L
    private var failures = 0L
    private var retries = 0L
    private var generation = 0L

    @Synchronized fun clear() {
        events.clear()
        successes = 0
        failures = 0
        retries = 0
        generation++
    }

    private fun active(): Boolean = runCatching { enabled() }.getOrDefault(false)

    @Synchronized fun begin(): Long? {
        if (!active()) { clear(); return null }
        return generation
    }

    private fun safeOperation(operation: String): String = when {
        SpotifyReadRetry.graphRead(operation) -> operation
        operation in setOf("followUsers", "unfollowUsers", "addToLibrary", "removeFromLibrary", "moveItemsInPlaylist", "removeFromPlaylist", "addToPlaylist", "Client read", "Client write", "Extended metadata", "Playlist follow", "HTTP metadata", "GraphQL decode", "Client decode", "Canvas result", "Canvas shape") -> operation
        else -> "Other operation"
    }

    private fun category(failure: Exception): String = when (failure) {
        is SpotifyHttpFailure -> "HTTP ${failure.status}"
        is SocketTimeoutException -> "Timeout"
        is UnknownHostException -> "DNS error"
        is SSLException -> "TLS error"
        is SocketException, is EOFException -> "Connection interrupted"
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
        while (events.size > 40) events.removeFirst()
    }

    fun success(ticket: Long?, operation: String, elapsedMs: Long) = record(ticket, operation, "OK", "${elapsedMs.coerceAtLeast(0)} ms")
    fun failure(ticket: Long?, operation: String, failure: Exception) {
        if (failure !is CancellationException) record(ticket, operation, "ERROR", category(failure))
    }
    fun retry(ticket: Long?, operation: String, wait: Long) = record(ticket, operation, "RETRY", "Wait ${wait.coerceIn(0, 5000)} ms")
    fun decodeFailure(ticket: Long?, operation: String) = record(ticket, operation, "ERROR", "JSON decode failed")
    fun graphFailure(ticket: Long?, operation: String) = record(ticket, operation, "ERROR", "GraphQL response error")

    /** Observation only: this must not increment HTTP success/error/retry counters. */
    fun canvasResult(ticket: Long?, outcome: CanvasDiagnosticOutcome, generated: Boolean?, returned: Int?) {
        if (ticket == null) return
        val detail = buildString {
            append(outcome.description)
            append("; backgroundGenerated=${generated?.toString() ?: "unknown"}")
            append("; backgroundsReturned=${returned?.coerceAtLeast(0)?.toString() ?: "unknown"}")
        }
        record(ticket, "Canvas result", "CANVAS", detail)
    }

    /** Fixed shape labels only; not a new HTTP event. */
    fun canvasShape(ticket: Long?, shape: CanvasResponseShape.Result) {
        if (ticket == null) return
        record(ticket, "Canvas shape", "CANVAS", shape.describe())
    }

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

    @Synchronized fun report(language: java.util.Locale, signedIn: Boolean, cache: SpotifyMetadataCache.Stats? = null): String {
        if (!active()) { clear(); return "" }
        return buildString {
            appendLine("Spotify Diagnostic Report")
            appendLine("Provider: metadata only")
            appendLine("Locale: ${language.toLanguageTag()}")
            appendLine("Session: ${if (signedIn) "signed in" else "guest"}")
            appendLine("Successful requests: $successes")
            appendLine("Errors: $failures")
            appendLine("Retries: $retries")
            if (cache != null) {
                appendLine("Cache hits: ${cache.hits}")
                appendLine("Cache misses: ${cache.misses}")
                appendLine("Cache entries: ${cache.entries}/64")
                appendLine("Cache payload: ${cache.bytes} bytes")
                appendLine("Cache evictions: ${cache.evictions}")
            }
            appendLine("Recent events (${events.size}/40):")
            append(events.joinToString("\n").ifBlank { "No events yet. Browse Spotify and reopen settings." })
        }
    }
}

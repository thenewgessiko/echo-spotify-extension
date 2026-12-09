package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyDiagnostics
import dev.brahmkshatriya.echo.extension.spotify.SpotifyHttpFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class SpotifyDiagnosticsTest {
    @Test fun disabledDoesNotStoreEvents() {
        var enabled = false
        val d = SpotifyDiagnostics { enabled }
        d.success(d.begin(), "home", 12)
        enabled = true
        assertTrue(d.report(Locale.ITALY, false).contains("Successful requests: 0"))
    }
    @Test fun reportsAreBoundedAndSanitized() {
        val d = SpotifyDiagnostics { true }
        repeat(205) { d.success(d.begin(), "home", it.toLong()) }
        d.failure(d.begin(), "secret search query", IllegalStateException("cookie=secret-token"))
        val report = d.report(Locale.ITALY, true)
        assertTrue(report.contains("Recent events (200/200)"))
        assertTrue(report.contains("Successful requests: 205"))
        assertTrue(report.contains("Locale: it-IT"))
        assertFalse(report.contains("secret"))
        assertTrue(report.contains("Other operation"))
    }
    @Test fun clearInvalidatesInFlightEvents() {
        val d = SpotifyDiagnostics { true }
        val ticket = d.begin()
        d.clear()
        d.success(ticket, "home", 1)
        assertTrue(d.report(Locale.ENGLISH, false).contains("Successful requests: 0"))
    }
    @Test fun retryAndDecodeAreReportedWithoutPayload() {
        val d = SpotifyDiagnostics { true }
        val ticket = d.begin()
        d.retry(ticket, "home", 1000)
        d.failure(ticket, "home", SpotifyHttpFailure(429, "secret"))
        d.decodeFailure(ticket, "GraphQL decode")
        val report = d.report(Locale.ENGLISH, true)
        assertTrue(report.contains("Retries: 1"))
        assertTrue(report.contains("Errors: 2"))
        assertTrue(report.contains("HTTP 429"))
        assertFalse(report.contains("secret"))
    }
    @Test fun observationPreservesResultAndCancellation() = runBlocking {
        val d = SpotifyDiagnostics { true }
        assertEquals("ok", d.observe("home") { "ok" })
        val cancelled = CancellationException("cancel")
        try {
            d.observe("home") { throw cancelled }
            fail("Expected cancellation")
        } catch (actual: CancellationException) { assertSame(cancelled, actual) }
        assertTrue(d.report(Locale.ENGLISH, false).contains("Errors: 0"))
        assertTrue(d.report(Locale.ENGLISH, false).contains("Successful requests: 1"))
    }
}

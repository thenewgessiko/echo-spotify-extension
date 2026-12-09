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
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale

class SpotifyAdvancedDiagnosticsTest {
    @Test fun ringKeeps200AndAuthCauseSurvivesOverflow() = runBlocking {
        var time = 0L
        var calls = 0
        val d = SpotifyDiagnostics(now = { time }) { true }
        val guard = SpotifyAuthBackoff { time }
        suspend fun request() {
            try {
                d.observe("Extended metadata") {
                    guard.acquire(d) { calls++; throw SocketTimeoutException("private URL/token") }
                }
                fail("Expected guard failure")
            } catch (_: SpotifyAuthenticationUnavailable) { }
        }
        request()
        repeat(245) { request() }
        val report = d.report(Locale.ITALY, true, cooldownRemainingMs = guard.remainingMs())
        assertEquals(1, calls)
        assertTrue(report.contains("Recent events (200/200)"))
        assertTrue(report.contains("Errors: 246"))
        assertTrue(report.contains("Authentication guard I/O failures: 1"))
        assertTrue(report.contains("Authentication cooldown blocks: 245"))
        assertTrue(report.contains("First authentication failure: Timeout at +0s"))
        assertTrue(report.contains("Authentication cooldown remaining: 15000 ms"))
        assertFalse(report.contains("private"))
        assertFalse(report.contains("token"))
        time = 15000
        assertEquals("ok", guard.acquire(d) { calls++; "ok" })
        val recovered = d.report(Locale.ITALY, true, cooldownRemainingMs = guard.remainingMs())
        assertTrue(recovered.contains("Authentication recoveries: 1"))
        assertTrue(recovered.contains("Last authentication recovery: +15s"))
        assertTrue(recovered.contains("Authentication cooldown remaining: 0 ms"))
        assertTrue(recovered.contains("Session seconds: 15"))
        assertEquals(2, calls)
    }

    @Test fun consecutiveFailuresKeepFirstAndLastSafeCategories() = runBlocking {
        var time = 0L
        val d = SpotifyDiagnostics(now = { time }) { true }
        val guard = SpotifyAuthBackoff { time }
        try { guard.acquire(d) { throw IOException("secret initial message") } }
        catch (_: SpotifyAuthenticationUnavailable) { }
        time = 15000
        try { guard.acquire(d) { throw UnknownHostException("private.example") } }
        catch (_: SpotifyAuthenticationUnavailable) { }
        assertEquals(30000L, guard.remainingMs())
        val report = d.report(Locale.ENGLISH, true)
        assertTrue(report.contains("First authentication failure: I/O failure (unspecified) at +0s"))
        assertTrue(report.contains("Last authentication failure: DNS error at +15s"))
        assertTrue(report.contains("Authentication guard I/O failures: 2"))
        assertFalse(report.contains("secret"))
        assertFalse(report.contains("private.example"))
    }

    @Test fun explicitFailureAndCancellationAreNotRecovery() = runBlocking {
        var time = 0L
        val d = SpotifyDiagnostics(now = { time }) { true }
        val guard = SpotifyAuthBackoff { time }
        try { guard.acquire(d) { throw IOException() } } catch (_: SpotifyAuthenticationUnavailable) { }
        time = 15000
        try { guard.acquire(d) { throw CancellationException() } } catch (_: CancellationException) { }
        try { guard.acquire(d) { throw IllegalStateException("denied") } } catch (_: IllegalStateException) { }
        val report = d.report(Locale.ENGLISH, false)
        assertTrue(report.contains("Authentication recoveries: 0"))
        assertTrue(report.contains("Authentication guard I/O failures: 1"))
        assertEquals(0L, guard.remainingMs())
    }

    @Test fun disableAndResetDiscardOldTicketsAndCounters() {
        var enabled = true
        var time = 0L
        val d = SpotifyDiagnostics(now = { time }) { enabled }
        val old = d.begin()
        d.authFailure(old, IOException())
        enabled = false
        assertEquals("", d.report(Locale.ENGLISH, false))
        enabled = true
        time = 20000
        d.authBlocked(old)
        d.authRecovered(old)
        d.authFailure(old, IOException())
        val report = d.report(Locale.ENGLISH, false)
        assertTrue(report.contains("Authentication guard I/O failures: 0"))
        assertTrue(report.contains("Authentication cooldown blocks: 0"))
        assertTrue(report.contains("Authentication recoveries: 0"))
        assertTrue(report.contains("First authentication failure: none"))
        assertTrue(report.contains("Session seconds: 0"))
    }

    @Test fun cacheRateUsesLookupsAndNeverDividesByZero() {
        val d = SpotifyDiagnostics { true }
        val empty = d.report(Locale.ITALY, true, SpotifyMetadataCache.Stats(0,0,0,0,0))
        assertTrue(empty.contains("Cache hit rate: n/a"))
        val used = d.report(Locale.ITALY, true, SpotifyMetadataCache.Stats(3,9,2,100,0), 4)
        assertTrue(used.contains("Cache hit rate: 25.0%"))
        assertTrue(used.contains("Shared read joins: 4"))
    }

    @Test fun diagnosticLabelsItalianAndFallback() {
        assertEquals("Copia report diagnostico", DiagnosticLabels.text("Copy diagnostic report", Locale.ITALY))
        assertEquals("Export diagnostic report (.txt)", DiagnosticLabels.text("Export diagnostic report (.txt)", Locale.ENGLISH))
        for (language in listOf("it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar")) {
            assertNotEquals("Copy diagnostic report", DiagnosticLabels.text("Copy diagnostic report", Locale.forLanguageTag(language)))
        }
    }
}

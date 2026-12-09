package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyDiagnostics
import dev.brahmkshatriya.echo.extension.spotify.CanvasDiagnosticOutcome
import dev.brahmkshatriya.echo.extension.spotify.CanvasResponseShape
import dev.brahmkshatriya.echo.extension.spotify.models.Canvas
import dev.brahmkshatriya.echo.extension.spotify.SpotifyHttpFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class SpotifyDiagnosticsTest {
    @Test fun canvasShapeDistinguishesNullMissingAndObject() {
        val inspect = CanvasResponseShape::inspect
        assertEquals(CanvasResponseShape.State.NULL, inspect("""{"data":{"trackUnion":{"canvas":null}}}""").canvas)
        assertEquals(CanvasResponseShape.State.MISSING, inspect("""{"data":{"trackUnion":{}}}""").canvas)
        assertEquals(CanvasResponseShape.State.OBJECT, inspect("""{"data":{"trackUnion":{"canvas":{"type":"VIDEO"}}}}""").canvas)
        assertEquals(CanvasResponseShape.State.MISSING, inspect("""{"data":{}}""").trackUnion)
        assertEquals(CanvasResponseShape.State.NOT_INSPECTED, inspect("""{"data":null}""").canvas)
    }

    @Test fun canvasShapeReportsAlternateFieldsWithoutExposingNamesOrValues() {
        val shape = CanvasResponseShape.inspect("""{"data":{"trackUnion":{"canvas":null,"privateCanvasField":{"url":"https://example.invalid/secret"}},"nested":{"canvasV2":{}}}}""")
        assertEquals(2, shape.alternateCanvasFields)
        val d = SpotifyDiagnostics { true }
        d.canvasShape(d.begin(), shape)
        val report = d.report(Locale.ENGLISH, true)
        assertTrue(report.contains("[CANVAS] Canvas shape"))
        assertTrue(report.contains("canvas=null; alternateCanvasFields=2"))
        assertFalse(report.contains("privateCanvasField"))
        assertFalse(report.contains("example.invalid"))
        assertFalse(report.contains("secret"))
        assertTrue(report.contains("Successful requests: 0"))
        assertTrue(report.contains("Errors: 0"))
    }

    @Test fun canvasShapeHonorsBoundsAndOptIn() {
        assertEquals(CanvasResponseShape.State.INVALID, CanvasResponseShape.inspect("not json").root)
        assertEquals(CanvasResponseShape.State.TOO_LARGE, CanvasResponseShape.inspect("x".repeat(131_073)).root)
        val shape = CanvasResponseShape.inspect("[" + List(600) { "0" }.joinToString(",") + "]")
        assertTrue(shape.scanLimited)
        var enabled = false
        val d = SpotifyDiagnostics { enabled }
        d.canvasShape(d.begin(), shape)
        enabled = true
        assertFalse(d.report(Locale.ENGLISH, true).contains("Canvas shape"))
        val ticket = d.begin()
        d.clear()
        d.canvasShape(ticket, shape)
        assertFalse(d.report(Locale.ENGLISH, true).contains("Canvas shape"))
    }

    private fun canvasResponse(type: String?, url: String?) = Canvas(
        data = Canvas.Data(trackUnion = Canvas.TrackUnion(canvas = Canvas.CanvasClass(type = type, url = url)))
    )

    @Test fun canvasDistinguishesMissingResponseAndConverterConditions() {
        val cases = listOf(
            Canvas() to CanvasDiagnosticOutcome.NO_DATA,
            Canvas(data = Canvas.Data()) to CanvasDiagnosticOutcome.NO_TRACK,
            Canvas(data = Canvas.Data(trackUnion = Canvas.TrackUnion())) to CanvasDiagnosticOutcome.NO_CANVAS,
            canvasResponse(null, "https://example.invalid/private") to CanvasDiagnosticOutcome.TYPE_MISSING,
            canvasResponse("IMAGE", "https://example.invalid/private") to CanvasDiagnosticOutcome.TYPE_UNSUPPORTED,
            canvasResponse("VIDEO_LOOP", null) to CanvasDiagnosticOutcome.URL_MISSING,
            canvasResponse("VIDEO_LOOP", "") to CanvasDiagnosticOutcome.URL_BLANK,
            canvasResponse("VIDEO_LOOP", "https://example.invalid/private") to CanvasDiagnosticOutcome.VIDEO_PRESENT,
        )
        cases.forEach { (response, expected) ->
            assertEquals(expected, CanvasDiagnosticOutcome.inspect(response))
        }
        // The real converter remains unchanged and independent of audio support.
        assertNull(canvasResponse("IMAGE", "https://example.invalid/private").toStreamable())
        assertNull(canvasResponse("VIDEO_LOOP", null).toStreamable())
        val stream = canvasResponse("VIDEO_LOOP", "https://example.invalid/private").toStreamable()
        assertEquals(dev.brahmkshatriya.echo.common.models.Streamable.MediaType.Background, stream?.type)
    }

    @Test fun canvasReportDoesNotExposeRawResponseOrChangeRequestCounters() {
        val d = SpotifyDiagnostics { true }
        val response = canvasResponse("VIDEO_secret", "https://example.invalid/secret-token")
        d.canvasResult(d.begin(), CanvasDiagnosticOutcome.inspect(response), true, 1)
        d.canvasResult(d.begin(), CanvasDiagnosticOutcome.REQUEST_FAILED, null, null)
        d.canvasResult(d.begin(), CanvasDiagnosticOutcome.DISABLED, false, 0)
        val report = d.report(Locale.ENGLISH, true)
        assertTrue(report.contains("[CANVAS] Canvas result"))
        assertTrue(report.contains("url=present; backgroundGenerated=true; backgroundsReturned=1"))
        assertTrue(report.contains("request=failed"))
        assertTrue(report.contains("enabled=false; request=skipped"))
        assertTrue(report.contains("Successful requests: 0"))
        assertTrue(report.contains("Errors: 0"))
        assertTrue(report.contains("Retries: 0"))
        assertFalse(report.contains("secret"))
        assertFalse(report.contains("example.invalid"))
    }

    @Test fun canvasReportHonorsOptInAndSessionGeneration() {
        var enabled = false
        val d = SpotifyDiagnostics { enabled }
        d.canvasResult(d.begin(), CanvasDiagnosticOutcome.NO_CANVAS, false, 0)
        enabled = true
        assertFalse(d.report(Locale.ENGLISH, true).contains("[CANVAS]"))
        val ticket = d.begin()
        d.clear()
        d.canvasResult(ticket, CanvasDiagnosticOutcome.VIDEO_PRESENT, true, 1)
        assertFalse(d.report(Locale.ENGLISH, true).contains("[CANVAS]"))
        repeat(45) { d.canvasResult(d.begin(), CanvasDiagnosticOutcome.NO_CANVAS, false, 0) }
        assertTrue(d.report(Locale.ENGLISH, true).contains("Recent events (40/40)"))
    }

    @Test fun disabledDoesNotStoreEvents() {
        var enabled = false
        val d = SpotifyDiagnostics { enabled }
        d.success(d.begin(), "home", 12)
        enabled = true
        assertTrue(d.report(Locale.ITALY, false).contains("Successful requests: 0"))
    }
    @Test fun reportsAreBoundedAndSanitized() {
        val d = SpotifyDiagnostics { true }
        repeat(45) { d.success(d.begin(), "home", it.toLong()) }
        d.failure(d.begin(), "secret search query", IllegalStateException("cookie=secret-token"))
        val report = d.report(Locale.ITALY, true)
        assertTrue(report.contains("Recent events (40/40)"))
        assertTrue(report.contains("Successful requests: 45"))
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

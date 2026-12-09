package dev.brahmkshatriya.echo.extension.spotify

import dev.brahmkshatriya.echo.extension.spotify.models.Canvas

/** Fixed diagnostic labels only. Never retain the server's type text, URI or URL. */
internal enum class CanvasDiagnosticOutcome(val description: String) {
    DISABLED("enabled=false; request=skipped"),
    REQUEST_FAILED("enabled=true; request=failed"),
    NO_DATA("enabled=true; request=ok; data=absent"),
    NO_TRACK("enabled=true; request=ok; trackUnion=absent"),
    NO_CANVAS("enabled=true; request=ok; canvas=absent"),
    TYPE_MISSING("enabled=true; request=ok; canvas=present; type=missing"),
    TYPE_UNSUPPORTED("enabled=true; request=ok; canvas=present; type=not VIDEO"),
    URL_MISSING("enabled=true; request=ok; canvas=present; type=VIDEO; url=absent"),
    URL_BLANK("enabled=true; request=ok; canvas=present; type=VIDEO; url=blank"),
    VIDEO_PRESENT("enabled=true; request=ok; canvas=present; type=VIDEO; url=present");

    companion object {
        fun inspect(response: Canvas): CanvasDiagnosticOutcome {
            val data = response.data ?: return NO_DATA
            val track = data.trackUnion ?: return NO_TRACK
            val canvas = track.canvas ?: return NO_CANVAS
            val type = canvas.type
            if (type.isNullOrBlank()) return TYPE_MISSING
            // Match the existing converter exactly; do not broaden supported types.
            if (!type.startsWith("VIDEO")) return TYPE_UNSUPPORTED
            val url = canvas.url ?: return URL_MISSING
            if (url.isBlank()) return URL_BLANK
            return VIDEO_PRESENT
        }
    }
}

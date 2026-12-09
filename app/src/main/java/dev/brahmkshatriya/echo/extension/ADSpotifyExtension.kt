package dev.brahmkshatriya.echo.extension

import android.annotation.SuppressLint
import android.app.Application
import dev.brahmkshatriya.echo.extension.spotify.Json
import java.io.File


@Suppress("unused")
class ADSpotifyExtension : SpotifyExtension() {

    @SuppressLint("PrivateApi")
    private fun getApplication(): Application {
        return Class.forName("android.app.ActivityThread").getMethod("currentApplication")
            .invoke(null) as Application
    }

    protected override suspend fun copyDiagnosticReport(report: String): Boolean {
        val context = runCatching { getApplication() }.getOrNull() ?: return false
        return DiagnosticReportAndroid.copy(context, report)
    }

    protected override suspend fun exportDiagnosticReport(report: String): String? {
        val context = runCatching { getApplication() }.getOrNull() ?: return null
        return DiagnosticReportAndroid.export(context, report)
    }

    override val filesDir by lazy { File(getApplication().filesDir, "spotify") }
    override val showWidevineStreams = false
 
    override suspend fun getKey(json: Json, accessToken: String, fileId: String): ByteArray {
        throw Exception("Playback is disabled in this metadata-only build")
    }
}

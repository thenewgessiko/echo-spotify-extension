package dev.brahmkshatriya.echo.extension.spotify

import dev.brahmkshatriya.echo.extension.Localization

import dev.brahmkshatriya.echo.common.helpers.ClientException
import dev.brahmkshatriya.echo.common.helpers.ContinuationCallback.Companion.await
import dev.brahmkshatriya.echo.common.settings.Settings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.internal.closeQuietly
import spotify.extendedmetadata.metadata.ExtendedMetadataProto
import spotify.extendedmetadata.metadata.ExtendedMetadataProto.BatchedExtensionResponse
import java.net.URLEncoder
import java.security.SecureRandom

class SpotifyApi {
    val json = Json()

    private val webMutex = Mutex()
    private val authBackoff = SpotifyAuthBackoff()
    val web = TokenManagerDesktop(this)

    @Volatile var settings: Settings? = null
    internal val metadataCache = SpotifyMetadataCache()
    internal val graphRequests = SpotifyRequestManager<String>()
    internal val trackRequests = SpotifyRequestManager<BatchedExtensionResponse>()

    private fun invalidateSharedReads() {
        graphRequests.invalidateSession()
        trackRequests.invalidateSession()
    }
    internal val diagnostics = SpotifyDiagnostics { settings?.getBoolean("spotify_diagnostics") == true }
    private var cachedDeviceId: String? = null

    val cookie get() = _cookie
    private var _cookie: String? = null
    fun setCookie(cookie: String?) {
        authBackoff.reset()
        invalidateSharedReads()
        metadataCache.invalidate(resetStats = true)
        diagnostics.clear()
        _cookie = cookie
        synchronized(web) { web.clear() }
        clientTokenManager.clear()
        authBackoff.reset()
        metadataCache.invalidate(resetStats = true)
        invalidateSharedReads()
    }

    val isDesktopPersona: Boolean
        get() = !_cookie.isNullOrBlank()

    fun deviceId(): String {
        cachedDeviceId?.let { return it }
        return synchronized(this) {
            cachedDeviceId?.let { return@synchronized it }
            val stored = settings?.getString(DEVICE_ID_KEY)?.takeIf { it.isNotBlank() }
            val id = stored ?: generateDeviceId().also {
                runCatching { settings?.putString(DEVICE_ID_KEY, it) }
            }
            cachedDeviceId = id
            id
        }
    }

    val clientTokenManager = ClientTokenManager(this)

    val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            val builder = request.newBuilder()
            val host = request.url.host

            val desktop = isDesktopPersona
            if (desktop) applyDesktopHeaders(builder) else applyWebHeaders(builder)

            // Preserve a language explicitly requested by an allowlisted content query.
            if (host == "api-partner.spotify.com") {
                request.header("Accept-Language")?.let { builder.header("Accept-Language", it) }
            }

            if (request.header("Accept") == null) {
                builder.header("Accept", "application/json")
            }

            val isClientTokenEndpoint = host.contains("clienttoken")
            if (!isClientTokenEndpoint) {
                web.accessToken?.let {
                    if (request.header("Authorization") == null)
                        builder.header("Authorization", "Bearer $it")
                }
                clientTokenManager.clientToken?.let {
                    builder.header("client-token", it)
                }
                builder.header(
                    "spotify-app-version",
                    if (desktop) DesktopConfig.appVersion else WebPlayerConfig.appVersion,
                )
            }

            chain.proceed(builder.build())
        }
        .build()

    private fun applyDesktopHeaders(builder: Request.Builder) {
        builder.header("User-Agent", DesktopConfig.userAgent)
        builder.header("App-Platform", DesktopConfig.PLATFORM_HEADER)
        builder.header("Accept-Language", DesktopConfig.ACCEPT_LANGUAGE)
    }

    private fun applyWebHeaders(builder: Request.Builder) {
        builder.header("User-Agent", WebPlayerConfig.USER_AGENT)
        builder.header("sec-ch-ua", WebPlayerConfig.SEC_CH_UA)
        builder.header("sec-ch-ua-mobile", WebPlayerConfig.SEC_CH_UA_MOBILE)
        builder.header("sec-ch-ua-platform", WebPlayerConfig.SEC_CH_UA_PLATFORM)
        builder.header("Origin", WebPlayerConfig.ORIGIN)
        builder.header("Referer", WebPlayerConfig.REFERER)
        builder.header("Sec-Fetch-Dest", "empty")
        builder.header("Sec-Fetch-Mode", "cors")
        builder.header("Sec-Fetch-Site", "same-site")
        builder.header("Accept-Language", WebPlayerConfig.ACCEPT_LANGUAGE)
        builder.header("App-Platform", WebPlayerConfig.APP_PLATFORM)
    }

    data class Response<T>(
        val json: T,
        val raw: String,
    )

    suspend fun graphCall(
        operationName: String,
        persistedQuery: String,
        variables: JsonObject = buildJsonObject { },
    ): String {
        val req = Request.Builder()
            .url("https://api-partner.spotify.com/pathfinder/v2/query")
            .apply { Localization.graphLanguage(operationName)?.let { header("Accept-Language", it) } }
            .post(
                buildJsonObject {
                    put("operationName", operationName)
                    put("variables", variables)
                    put("extensions", extensions(persistedQuery))
                }.toString().toRequestBody("application/json".toMediaType())
            )
        val ticket = diagnostics.begin()
        val read = SpotifyReadRetry.graphRead(operationName)
        if (!read) metadataCache.invalidate()
        val res = try {
            callGetBody(req.build(), read, operationName)
        } finally {
            if (!read) metadataCache.invalidate()
        }
        if (res.contains("\"errors\"")) {
            diagnostics.graphFailure(ticket, operationName)
            throw Exception("GraphQL Error in $operationName: $res")
        }
        return res
    }

    suspend inline fun <reified T> graphQuery(
        operationName: String,
        persistedQuery: String,
        variables: JsonObject = buildJsonObject { },
        print: Boolean = false,
    ): Response<T> {
        val raw = graphCall(operationName, persistedQuery, variables)
        if (print) println(raw)
        return decodeDiagnosticResponse(raw, "GraphQL decode")
    }

    suspend inline fun <reified T> clientQuery(path: String): Response<T> {
        val raw = callGetBody(
            Request.Builder()
                .url("https://spclient.wg.spotify.com/$path")
                .build(),
            isRetryableClientRead(path), "Client read"
        )
        return decodeDiagnosticResponse(raw, "Client decode")
    }

    suspend inline fun <reified T> clientMutate(path: String, data: JsonObject): Response<T> {
        invalidateMetadataCache()
        return try {
            val raw = callGetBody(
                Request.Builder()
                    .url("https://spclient.wg.spotify.com/$path")
                    .post(data.toString().toRequestBody("application/json".toMediaType()))
                    .build(), diagnosticOperation = "Client write"
            )
            decodeDiagnosticResponse<T>(raw, "Client decode")
        } finally {
            invalidateMetadataCache()
        }
    }

    @PublishedApi
    internal fun invalidateMetadataCache() = metadataCache.invalidate()

    internal suspend inline fun <reified T> cachedGraphQuery(
        operationName: String,
        persistedQuery: String,
        variables: JsonObject,
    ): Response<T> {
        val uri = (variables["uri"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
        if (!SpotifyMetadataCache.supports(operationName, uri)) return graphQuery<T>(operationName, persistedQuery, variables)
        val locale = java.util.Locale.getDefault().toLanguageTag()
        val key = SpotifyMetadataCache.Key(operationName, locale, "$persistedQuery:$variables")
        val lookup = metadataCache.lookup(key)
        if (lookup.bytes != null) {
            val raw = lookup.bytes.toString(Charsets.UTF_8)
            try {
                return decodeDiagnosticResponse<T>(raw, "GraphQL decode")
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                metadataCache.discard(lookup.ticket)
            }
        }
        // Only the already allowlisted metadata-cache misses are coalesced.
        // Share the raw immutable payload; every caller retains its original decoder.
        val raw = graphRequests.share(lookup.ticket) {
            graphCall(operationName, persistedQuery, variables)
        }
        val result = decodeDiagnosticResponse<T>(raw, "GraphQL decode")
        // Never cache partial/missing identity payloads. Keep the existing decoder and converter.
        val complete = when (val item = result.json) {
            is dev.brahmkshatriya.echo.extension.spotify.models.GetAlbum ->
                item.data.albumUnion.uri == uri && !item.data.albumUnion.name.isNullOrBlank()
            is dev.brahmkshatriya.echo.extension.spotify.models.ArtistOverview ->
                item.data.artistUnion.uri == uri && !item.data.artistUnion.profile?.name.isNullOrBlank()
            is dev.brahmkshatriya.echo.extension.spotify.models.GetTrack ->
                item.data.trackUnion.uri == uri && !item.data.trackUnion.name.isNullOrBlank()
            else -> false
        }
        if (complete && locale == java.util.Locale.getDefault().toLanguageTag()) {
            metadataCache.put(lookup.ticket, result.raw.toByteArray(Charsets.UTF_8), SpotifyMetadataCache.ttlLimitMs(operationName))
        }
        return result
    }

    internal suspend fun cachedTrackMetadata(id: String): BatchedExtensionResponse {
        val path = "extended-metadata/v0/extended-metadata"
        if (!SpotifyMetadataCache.supports("Extended metadata", id)) return clientMutateProto(path, id)
        val locale = java.util.Locale.getDefault().toLanguageTag()
        val lookup = metadataCache.lookup(SpotifyMetadataCache.Key("Extended metadata", locale, id))
        if (lookup.bytes != null) {
            try {
                return BatchedExtensionResponse.parseFrom(lookup.bytes)
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                metadataCache.discard(lookup.ticket)
            }
        }
        // Despite the legacy method name, this fixed protobuf request is metadata-only.
        val result = trackRequests.share(lookup.ticket) { clientMutateProto(path, id) }
        val ttl = runCatching { trackMetadataTtl(result, id) }.getOrNull()
        if (ttl != null && locale == java.util.Locale.getDefault().toLanguageTag()) {
            metadataCache.put(lookup.ticket, result.toByteArray(), ttl)
        }
        return result
    }

    // Only cache complete, successfully parsed track metadata, respecting explicit TTLs.
    // The existing response includes audio-file descriptors, not audio bytes or keys.
    private fun trackMetadataTtl(result: BatchedExtensionResponse, uri: String): Long? {
        var ttlSeconds = 120L
        val kinds = listOf(ExtendedMetadataProto.ExtensionKind.TRACK_V4, ExtendedMetadataProto.ExtensionKind.AUDIO_FILES)
        for (kind in kinds) {
            val array = result.extendedMetadataList.firstOrNull { it.extensionKind == kind } ?: return null
            val entity = array.extensionDataList.firstOrNull() ?: return null
            if (entity.hasEntityUri() && entity.entityUri != uri) return null
            if (!entity.hasExtensionData() || entity.extensionData.value.isEmpty) return null
            if (entity.header.hasStatusCode() && entity.header.statusCode != 200) return null
            val advertised = if (entity.header.hasCacheTtlInSeconds() && entity.header.cacheTtlInSeconds != 0L)
                entity.header.cacheTtlInSeconds
            else if (array.header.hasCacheTtlInSeconds()) array.header.cacheTtlInSeconds else null
            if (advertised != null) {
                if (advertised <= 0) return null
                ttlSeconds = minOf(ttlSeconds, advertised)
            }
            if (kind == ExtendedMetadataProto.ExtensionKind.TRACK_V4) {
                val track = ExtendedMetadataProto.Track.parseFrom(entity.extensionData.value)
                if (!track.hasGid() || track.gid.size() != 16 || track.name.isBlank()) return null
            } else {
                val files = spotify.extendedmetadata.audiofiles.AudioFilesExtensionProto.AudioFilesExtensionResponse.parseFrom(entity.extensionData.value)
                if (files.filesList.isEmpty()) return null
            }
        }
        return ttlSeconds * 1000L
    }

    @PublishedApi
    internal fun diagnosticTicket(): Long? = diagnostics.begin()

    @PublishedApi
    internal fun reportDecodeFailure(ticket: Long?, operation: String) = diagnostics.decodeFailure(ticket, operation)

    @PublishedApi
    internal inline fun <reified T> decodeDiagnosticResponse(raw: String, operation: String): Response<T> {
        val ticket = diagnosticTicket()
        return try {
            Response(json.decode<T>(raw), raw)
        } catch (failure: Exception) {
            if (failure !is kotlinx.coroutines.CancellationException) reportDecodeFailure(ticket, operation)
            throw failure
        }
    }

    fun buildExtendedMetadataRequest(
        entityUris: List<String>,
        extensionKinds: List<ExtendedMetadataProto.ExtensionKind>
    ): ByteArray {
        val request = ExtendedMetadataProto.BatchedEntityRequest.newBuilder()
            .setHeader(ExtendedMetadataProto.BatchedEntityRequestHeader.getDefaultInstance())
            .addAllEntityRequest(
                entityUris.map { uri ->
                    ExtendedMetadataProto.EntityRequest.newBuilder()
                        .setEntityUri(uri)
                        .addAllQuery(
                            extensionKinds.map { kind ->
                                ExtendedMetadataProto.ExtensionQuery.newBuilder()
                                    .setExtensionKind(kind)
                                    .build()
                            }
                        )
                        .build()
                }
            )
            .build()

        return request.toByteArray()
    }


    suspend inline fun clientMutateProto(path: String, mediaId: String): BatchedExtensionResponse {
        val requestBytes = buildExtendedMetadataRequest(entityUris = listOf(mediaId), extensionKinds = listOf(
            ExtendedMetadataProto.ExtensionKind.TRACK_V4,
            ExtendedMetadataProto.ExtensionKind.AUDIO_FILES
        ))
        val raw = callGetBodyBytes(
            Request.Builder()
                .url("https://spclient.wg.spotify.com/$path")
                .header("Accept", "application/x-protobuf")
                .header("Content-Type", "application/x-protobuf")
                .post(requestBytes.toRequestBody("application/x-protobuf".toMediaType()))
                .build()
        )

        return BatchedExtensionResponse.parseFrom(raw)
    }

    @PublishedApi
    internal fun isRetryableClientRead(path: String): Boolean = SpotifyReadRetry.clientRead(path)

    suspend fun callGetBody(request: Request, retryRead: Boolean = false, diagnosticOperation: String = "HTTP metadata"): String =
        diagnostics.observe(diagnosticOperation) { ticket ->
            runCatching {
                getWebAccessToken()
                clientTokenManager.ensureValid()
            }.getOrElse {
                val id = userId
                if (id != null && it is TokenManagerDesktop.Error) throw ClientException.Unauthorized(id)
                throw it
            }
            val response = SpotifyReadRetry.execute(retryRead, onRetry = { wait ->
                diagnostics.retry(ticket, diagnosticOperation, wait)
            }) {
                call(request).use { it.body.string() }
            }
            if (response.startsWith('{')) response else {
                throw Exception("Invalid response: $response")
            }
        }

    suspend fun callGetBodyBytes(request: Request): ByteArray = diagnostics.observe("Extended metadata") {
        runCatching {
            getWebAccessToken()
            clientTokenManager.ensureValid()
        }.getOrElse {
            val id = userId
            if (id != null && it is TokenManagerDesktop.Error) throw ClientException.Unauthorized(id)
            throw it
        }
        val response = call(request)
        if (!response.isSuccessful) {
            throw RuntimeException(
                "Extended metadata request failed: ${response.code} ${response.message}"
            )
        } else response.body.bytes()
    }


    private fun extensions(persistedQuery: String): JsonObject {
        return buildJsonObject {
            putJsonObject("persistedQuery") {
                put("version", 1)
                put("sha256Hash", persistedQuery)
            }
        }
    }

    private suspend fun call(
        request: Request, ignore: Boolean = false, auth: String? = null,
    ) = run {
        val req = if (auth == null) request
        else request.newBuilder().addHeader("Authorization", "Bearer $auth").build()
        val res = client.newCall(req).await()
        if (ignore || res.isSuccessful) res
        else {
            val failure = SpotifyHttpFailure(res.code, res.header("Retry-After"))
            res.closeQuietly()
            throw failure
        }
    }

    internal fun authCooldownRemainingMs(): Long = authBackoff.remainingMs()

    suspend fun getWebAccessToken(): String {
        return webMutex.withLock {
            authBackoff.acquire(diagnostics, onRuntimeReset = {
                // Only transient web authentication state and same-account metadata.
                // Do not change credentials, device identity, or the guard's cooldown.
                synchronized(web) { web.clear() }
                metadataCache.invalidate()
                // Cache generation isolates new reads and rejects old cache writes.
                // Do not cancel active shared reads or reset the separate client token.
            }) { web.getToken() }
        }
    }

    suspend fun followPlaylist(playlistId: String, shouldFollow: Boolean): Unit = diagnostics.observe("Playlist follow") {
        metadataCache.invalidate()
        try {
            runCatching {
                getWebAccessToken()
                clientTokenManager.ensureValid()
            }
            val url = "https://api.spotify.com/v1/playlists/$playlistId/followers"
            val requestBuilder = Request.Builder().url(url)
            if (shouldFollow) {
                requestBuilder.put("{}".toRequestBody("application/json".toMediaType()))
            } else {
                requestBuilder.delete()
            }
            val req = requestBuilder.build()
            val response = call(req)
            if (!response.isSuccessful) {
                throw Exception("Failed to update playlist library state: ${response.code} ${response.message}")
            }
        } finally {
            metadataCache.invalidate()
        }
    }

    var userId: String? = null
    fun setUser(id: String?) {
        val changed = userId != id
        userId = id
        if (changed) {
            authBackoff.reset()
            diagnostics.clear()
            metadataCache.invalidate(resetStats = true)
            invalidateSharedReads()
        }
    }

    companion object {
        private const val DEVICE_ID_KEY = "5911f7cd0d3cb8e1fdf731f0c57303cd353c96d8"

        private fun generateDeviceId(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun urlEncode(data: String): String = URLEncoder.encode(data, "UTF-8")
    }
}

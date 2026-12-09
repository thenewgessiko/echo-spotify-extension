package dev.brahmkshatriya.echo.extension

import com.google.protobuf.Any as ProtoAny
import com.google.protobuf.ByteString
import dev.brahmkshatriya.echo.common.models.Message
import dev.brahmkshatriya.echo.common.settings.SettingCategory
import dev.brahmkshatriya.echo.common.settings.SettingOnClick
import dev.brahmkshatriya.echo.common.settings.Settings
import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import spotify.extendedmetadata.metadata.ExtendedMetadataProto as P

class SpotifyMetadataIntegrationTest {
    private fun gid(value: Int) = ByteString.copyFrom(ByteArray(16) { value.toByte() })
    private fun response(track: P.Track): P.BatchedExtensionResponse = P.BatchedExtensionResponse.newBuilder()
        .addExtendedMetadata(P.EntityExtensionDataArray.newBuilder()
            .setExtensionKind(P.ExtensionKind.TRACK_V4)
            .addExtensionData(P.EntityExtensionData.newBuilder()
                .setExtensionData(ProtoAny.newBuilder().setValue(track.toByteString()))))
        .build()

    @Test fun protobufConverterUsesTypedIsrcDateAndAllArtists() {
        val track = P.Track.newBuilder().setGid(gid(1)).setName("Track (Remix)")
            .setDuration(123456).setNumber(2).setDiscNumber(1)
            .setAlbum(P.Album.newBuilder().setGid(gid(2)).setName("Album")
                .setDate(P.Date.newBuilder().setYear(2024).setMonth(6).setDay(5)))
            .addArtist(P.Artist.newBuilder().setGid(gid(3)).setName("Main"))
            .addArtist(P.Artist.newBuilder().setGid(gid(4)).setName("Guest"))
            .addArtistWithRole(P.ArtistWithRole.newBuilder().setArtistGid(gid(3)).setArtistName("Main")
                .setRole(P.ArtistWithRole.ArtistRole.ARTIST_ROLE_MAIN_ARTIST))
            .addExternalId(P.ExternalId.newBuilder().setType("upc").setId("123456789012"))
            .addExternalId(P.ExternalId.newBuilder().setType("isrc").setId("USABC2400001"))
            .build()
        val converted = response(track).toTrack(false, false, false)
        assertEquals("USABC2400001", converted.isrc)
        assertEquals(123456L, converted.duration)
        assertEquals(AdvancedMetadata.releaseDate(2024, 6, 5), converted.releaseDate)
        assertEquals(listOf("Main", "Guest"), converted.artists.map { it.name })
        assertEquals("Main artist", converted.artists.first().subtitle)
        assertEquals(2L, converted.albumOrderNumber)
        assertTrue(converted.streamables.isEmpty())
    }

    @Test fun cacheClearButtonClearsThenEmitsHostMessage() = runBlocking {
        val extension = SpotifyExtension()
        extension.setSettings(MemorySettings())
        val messages = MutableSharedFlow<Message>(replay = 1)
        extension.setMessageFlow(messages)
        val cache = extension.api.metadataCache
        val key = SpotifyMetadataCache.Key("getAlbum", "en", "fixture")
        cache.put(cache.lookup(key).ticket, byteArrayOf(1), 1000)
        assertEquals(1, cache.stats().entries)
        fun button(items: List<dev.brahmkshatriya.echo.common.settings.Setting>) = items
            .filterIsInstance<SettingCategory>().flatMap { it.items }
            .filterIsInstance<SettingOnClick>().single { it.key == "spotify_clear_metadata_cache" }
        button(extension.getSettingItems()).onClick()
        assertEquals(0, cache.stats().entries)
        assertEquals(0L, cache.stats().misses)
        val success = HomeCustomizationLabels.text("Metadata cache cleared successfully.")
        assertEquals(success, messages.replayCache.single().message)
        assertEquals(success, button(extension.getSettingItems()).summary)
    }

    private class MemorySettings : Settings {
        private val data = mutableMapOf<String, Any?>()
        override fun getString(key: String) = data[key] as? String
        override fun putString(key: String, value: String?) { data[key] = value }
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String) = data[key] as? Set<String>
        override fun putStringSet(key: String, value: Set<String>?) { data[key] = value }
        override fun getInt(key: String) = data[key] as? Int
        override fun putInt(key: String, value: Int?) { data[key] = value }
        override fun getBoolean(key: String) = data[key] as? Boolean
        override fun putBoolean(key: String, value: Boolean?) { data[key] = value }
    }
}

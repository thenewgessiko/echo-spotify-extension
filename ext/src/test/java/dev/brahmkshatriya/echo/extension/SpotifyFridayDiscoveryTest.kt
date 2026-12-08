package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import dev.brahmkshatriya.echo.extension.spotify.models.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SpotifyFridayDiscoveryTest {
    private val itId = "spotify:playlist:37i9dQZF1DWVKDF4ycOESi"
    private val gbId = "spotify:playlist:abcdefghijklmnopqrstuv"
    private val radarId = "spotify:playlist:ABCDEFGHIJKLMNOPQRSTUV"
    private val generic = "spotify:playlist:0000000000000000000001"
    private val url = "https://i.scdn.co/image/week-one"
    private fun playlist(id: String, title: String, official: Boolean = true, image: String? = url) = Item.Playlist(
        typename = "Playlist", uri = id, name = title,
        ownerV2 = Item.OwnerWrapper(data = Item.User(typename = "User", uri = if (official) "spotify:user:spotify" else "spotify:user:other")),
        images = image?.let { Images(items = listOf(Artwork(sources = listOf(Source(width = 640L, url = it))))) }
    )
    private fun sections(vararg items: Item.Playlist) = Sections(items = listOf(Sections.SectionItem(
        sectionItems = Sections.Items(items = items.map { Sections.ItemsItem(Item.Wrapper(data = it), it.uri!!) })
    )))
    @Test fun marketFromAccountAndNotFixedItaly() {
        val data = sections(playlist(itId, "New Music Friday Italia"), playlist(gbId, "New Music Friday UK"))
        assertEquals(gbId, NewMusicFridayDiscovery.select("GB", data).friday.uri)
        assertEquals(itId, NewMusicFridayDiscovery.select("IT", data).friday.uri)
        assertEquals(NewMusicFridayDiscovery.GLOBAL, NewMusicFridayDiscovery.select("JP", data).friday.uri)
    }
    @Test fun onlyOfficialPersonalizedRadarFromAccountFeed() {
        val fake = playlist(radarId, "Release Radar", false)
        assertNull(NewMusicFridayDiscovery.select("IT", sections(fake)).radar)
        val real = playlist(radarId, "Release Radar")
        assertEquals(radarId, NewMusicFridayDiscovery.select("IT", sections(real)).radar?.uri)
    }
    @Test fun genericAccountCandidateBeforeGlobal() {
        val data = sections(playlist(NewMusicFridayDiscovery.GLOBAL, "New Music Friday"), playlist(generic, "New Music Friday"))
        assertEquals(generic, NewMusicFridayDiscovery.select("CA", data).friday.uri)
    }
    @Test fun coverRefreshAndCacheIsolation() = runTest {
        var time = 0L
        var image = url
        var calls = 0
        val cache = SpotifyMetadataCache(now = { time })
        suspend fun read() = NewMusicFridayDiscovery.resolve(cache, null, null, { "GB" }, {
            calls++
            sections(playlist(gbId, "New Music Friday UK", image = image))
        }, { null })
        assertEquals(url, read().friday.art?.url)
        image = "https://i.scdn.co/image/week-two"
        assertEquals(url, read().friday.art?.url)
        assertEquals(1, calls)
        time = 120_000L
        assertEquals(image, read().friday.art?.url)
        cache.invalidate()
        assertEquals(image, read().friday.art?.url)
        assertEquals(3, calls)
    }
    @Test fun globalCoverFallbackAndFailure() = runTest {
        val cache = SpotifyMetadataCache()
        val result = NewMusicFridayDiscovery.resolve(cache, null, null, { error("offline") }, { error("offline") }, { id ->
            playlist(id, "New Music Friday")
        })
        assertEquals(NewMusicFridayDiscovery.GLOBAL, result.friday.uri)
        assertEquals(url, result.friday.art?.url)
        assertNull(result.radar)
    }
    @Test fun accentSafe() {
        assertEquals("#5043B8", NewMusicFridayDiscovery.accent(null))
        assertEquals("#5043B8", NewMusicFridayDiscovery.accent("invalid"))
        assertNotEquals("#5043B8", NewMusicFridayDiscovery.accent("#FFFFFF"))
    }
}

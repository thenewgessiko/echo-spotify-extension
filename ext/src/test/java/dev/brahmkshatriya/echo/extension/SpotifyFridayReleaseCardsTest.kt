package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import dev.brahmkshatriya.echo.extension.spotify.models.Item
import dev.brahmkshatriya.echo.extension.spotify.models.Sections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SpotifyFridayReleaseCardsTest {
    private val radar = "spotify:playlist:ABCDEFGHIJKLMNOPQRSTUV"
    private val other = "spotify:playlist:abcdefghijklmnopqrstuv"
    private val rome = TimeZone.getTimeZone("Europe/Rome")
    private fun time(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0) =
        Calendar.getInstance(rome).apply { clear(); set(year, month - 1, day, hour, minute) }.timeInMillis
    private fun sections(vararg items: Item.Playlist) = Sections(items = listOf(Sections.SectionItem(
        sectionItems = Sections.Items(items = items.map { Sections.ItemsItem(Item.Wrapper(data = it), it.uri.orEmpty()) })
    )))
    private fun playlist(uri: String = radar, title: String = "Release Radar", official: Boolean = true) =
        Item.Playlist(typename = "Playlist", uri = uri, name = title,
            ownerV2 = Item.OwnerWrapper(data = Item.User(typename = "User", uri = if (official) "spotify:user:spotify" else "spotify:user:other")))

    @Test fun changesAtLocalFridayAndStaysStableAcrossDst() {
        val thursday = FridayReleaseCards.colors(time(2026, 10, 22, 23, 59), rome)
        val friday = FridayReleaseCards.colors(time(2026, 10, 23), rome)
        assertNotEquals(thursday.friday, friday.friday)
        assertNotEquals(thursday.radar, friday.radar)
        assertNotEquals(friday.friday, friday.radar)
        assertEquals(friday, FridayReleaseCards.colors(time(2026, 10, 29, 23, 59), rome))
        assertNotEquals(friday, FridayReleaseCards.colors(time(2026, 10, 30), rome))
        assertNotEquals(FridayReleaseCards.colors(time(2026, 12, 31, 23, 59), rome),
            FridayReleaseCards.colors(time(2027, 1, 1), rome))
    }

    @Test fun requiresOfficialOwnerAndExactRadarName() {
        assertEquals(radar, FridayReleaseCards.findRadar(sections(playlist())))
        assertEquals(radar, FridayReleaseCards.findRadar(sections(playlist(title = "Radar delle uscite"))))
        assertNull(FridayReleaseCards.findRadar(sections(playlist(official = false), playlist(title = "Release Radar 2026"))))
        assertNull(FridayReleaseCards.findRadar(sections(playlist(uri = "spotify:playlist:invalid"))))
        assertNull(FridayReleaseCards.findRadar(null, sections(playlist(title = "New Music Friday"))))
    }

    @Test fun localizedRadarNamesRemainExactAndRequireOfficialOwner() {
        for (name in listOf("Radar de Novidades", "Radar ultime uscite", "Radar delle nuove uscite", "新歌雷達", "\u200fرادار الإصدارات", "Ｒｅｌｅａｓｅ Ｒａｄａｒ")) {
            assertEquals(name, radar, FridayReleaseCards.findRadar(sections(playlist(title = name))))
            assertTrue(FridayReleaseCards.isReadOnlyRelease(playlist(title = name)))
            assertNull(FridayReleaseCards.findRadar(sections(playlist(title = name, official = false))))
            assertNull(FridayReleaseCards.findRadar(sections(playlist(title = "$name 2026"))))
        }
    }

    @Test fun liveMusicThenHomePrecedesBrowseAndCachedUri() = runTest {
        val cache = SpotifyMetadataCache()
        assertEquals(other, FridayReleaseCards.resolveRadar(cache, null, null) { sections(playlist(uri = other)) }?.uri)
        assertEquals(radar, FridayReleaseCards.resolveRadar(cache, sections(playlist()), sections(playlist(uri = other))) { error("No browse needed") }?.uri)
        assertEquals(radar, FridayReleaseCards.resolveRadar(cache, null, null) { error("No browse needed") }?.uri)
    }

    @Test fun cacheExpiresAndAccountInvalidationPreventsReuse() = runTest {
        var now = 0L
        var calls = 0
        val cache = SpotifyMetadataCache(now = { now })
        suspend fun read(uri: String) = FridayReleaseCards.resolveRadar(cache, null, null) { calls++; sections(playlist(uri = uri)) }?.uri
        assertEquals(radar, read(radar)); assertEquals(radar, read(other)); assertEquals(1, calls)
        now = 120_000L
        assertEquals(other, read(other)); assertEquals(2, calls)
        cache.invalidate(resetStats = true)
        assertEquals(radar, read(radar)); assertEquals(3, calls)
    }

    @Test fun absentRadarDoesNotInventPlaylistAndFailedReadCanRetry() = runTest {
        val cache = SpotifyMetadataCache()
        assertNull(FridayReleaseCards.resolveRadar(cache, null, null) { error("offline") })
        assertNull(FridayReleaseCards.resolveRadar(cache, null, null) { sections() })
        assertNull(FridayReleaseCards.resolveRadar(cache, null, null) { error("negative cache") })
        assertEquals(radar, FridayReleaseCards.resolveRadar(cache, sections(playlist()), null) { error("no browse") }?.uri)
    }

    @Test fun regionalEditionDependsOnAccountCountryAndGlobalNeverChanges() {
        val italy = NewMusicFriday.playlists.first()
        val global = NewMusicFriday.playlists.last()
        val brazil = playlist(uri = other, title = "New Music Friday Brasil")
        val items = listOf(playlist(italy.uri, italy.title), brazil, playlist(global.uri, global.title))
        assertEquals(listOf(italy.uri, global.uri), FridayReleaseCards.selectEditorial("IT", items).map { it.uri })
        assertEquals(listOf(other, global.uri), FridayReleaseCards.selectEditorial("BR", items).map { it.uri })
        assertEquals(listOf(global.uri), FridayReleaseCards.selectEditorial("JP", items).map { it.uri })
        assertEquals(listOf(global.uri), FridayReleaseCards.selectEditorial(null, items).map { it.uri })
        assertEquals(listOf(global.uri), FridayReleaseCards.selectEditorial("BR", listOf(brazil.copy(ownerV2 = null))).map { it.uri })
        assertEquals("New Music Friday Brasil", FridayReleaseCards.regionalQuery("BR"))
    }

    @Test fun marketSearchOnlyIfMissingAndNoItalyForForeignAccount() = runTest {
        val global = NewMusicFriday.playlists.last()
        var calls = 0
        val result = FridayReleaseCards.resolveEditorial(null, null, { "BR" }, { sections() }) { q ->
            calls++
            assertEquals("New Music Friday Brasil", q)
            listOf(playlist(other, q))
        }
        assertEquals(listOf(other, global.uri), result.map { it.uri })
        assertEquals(1, calls)
        assertEquals(listOf(global.uri), FridayReleaseCards.resolveEditorial(null, null, { error("offline") }, { error("no browse") }, { error("no search") }).map { it.uri })
    }

    @Test fun nativeRadarTitleSurvivesCacheAndLiveRefresh() = runTest {
        val cache = SpotifyMetadataCache()
        val name = "Radar de Novidades"
        val first = FridayReleaseCards.resolveRadar(cache, null, null) { sections(playlist(title = name)) }
        assertEquals(FridayReleaseCards.Radar(radar, name), first)
        assertEquals(first, FridayReleaseCards.resolveRadar(cache, null, null) { error("cache expected") })
        val native = "新歌雷達"
        val live = FridayReleaseCards.resolveRadar(cache, sections(playlist(title = native)), null) { error("no browse") }
        assertEquals(FridayReleaseCards.Radar(radar, native), live)
        assertEquals(live, FridayReleaseCards.resolveRadar(cache, null, null) { error("cache expected") })
        cache.invalidate(resetStats = true)
        assertNull(FridayReleaseCards.resolveRadar(cache, null, null) { sections(playlist(official = false)) })
    }

    @Test fun cancellationPropagates() = runTest {
        try {
            FridayReleaseCards.resolveRadar(SpotifyMetadataCache(), null, null) { throw CancellationException("cancel") }
            fail("Cancellation must propagate")
        } catch (_: CancellationException) { }
    }
}

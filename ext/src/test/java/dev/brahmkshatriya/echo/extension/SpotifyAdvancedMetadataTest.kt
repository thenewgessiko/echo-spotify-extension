package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.common.models.Album
import dev.brahmkshatriya.echo.common.models.Artist
import dev.brahmkshatriya.echo.common.models.Track
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class SpotifyAdvancedMetadataTest {
    @Test fun onlyTypedValidIsrcsAreAccepted() {
        assertEquals("USABC2400001", AdvancedMetadata.selectIsrc(listOf("upc" to "123456789012", "ISRC" to "us-abc-24-00001")))
        assertNull(AdvancedMetadata.selectIsrc(listOf("upc" to "USABC2400001")))
        assertNull(AdvancedMetadata.selectIsrc(listOf("isrc" to "bad")))
        assertNull(AdvancedMetadata.selectIsrc(listOf("isrc" to "USABC2400001", "isrc" to "USABC2400002")))
        assertEquals("USABC2400001", AdvancedMetadata.selectIsrc(listOf("isrc" to "USABC2400001", "ISRC" to "usabc2400001")))
    }

    @Test fun durationsAndTrackNumbersMustBePositive() {
        assertNull(AdvancedMetadata.positive(null))
        assertNull(AdvancedMetadata.positive(0))
        assertNull(AdvancedMetadata.positive(-1))
        assertEquals(269728L, AdvancedMetadata.positive(269728))
    }

    @Test fun releaseDatesAreValidatedWithoutTimezoneDayShift() {
        val old = TimeZone.getDefault()
        try {
            for (zone in listOf("Europe/Rome", "America/Los_Angeles")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                val date = AdvancedMetadata.releaseDate("2024-02-29T00:00:00Z", "DAY", null)!!
                val cal = Calendar.getInstance().apply { timeInMillis = date.epochTimeMs }
                assertEquals(2024, cal.get(Calendar.YEAR))
                assertEquals(Calendar.FEBRUARY, cal.get(Calendar.MONTH))
                assertEquals(29, cal.get(Calendar.DAY_OF_MONTH))
            }
            assertNull(AdvancedMetadata.releaseDate(2023, 2, 29))
            assertNull(AdvancedMetadata.releaseDate(2024, 13, 1))
            assertNull(AdvancedMetadata.releaseDate(2024, null, 2))
            assertNull(AdvancedMetadata.releaseDate("bad", null, null))
            assertNull(AdvancedMetadata.releaseDate("2024-02-30T00:00:00Z", "DAY", null))
            assertEquals(AdvancedMetadata.releaseDate(2024), AdvancedMetadata.releaseDate("2024-06-05T00:00:00Z", "YEAR", null))
            assertEquals(AdvancedMetadata.releaseDate(2024, 6), AdvancedMetadata.releaseDate("2024-06-05T00:00:00.000Z", "MONTH", null))
        } finally { TimeZone.setDefault(old) }
    }

    @Test fun collaborationOrderAndDistinctArtistIdsArePreserved() {
        val a = Artist("spotify:artist:a", "Same name")
        val b = Artist("spotify:artist:b", "Same name")
        val c = Artist("spotify:artist:c", "Guest")
        val result = AdvancedMetadata.mergeArtists(listOf(a, b), listOf(a.copy(subtitle = "Main artist"), c, c))
        assertEquals(listOf(a.id, b.id, c.id), result.map { it.id })
        assertEquals("Main artist", result.first().subtitle)
    }

    @Test fun missingExtendedFieldsKeepSameRecordingMetadata() {
        val date = AdvancedMetadata.releaseDate(2024, 6, 5)
        val original = Track("spotify:track:one", "Title (Remix)", duration = 123456,
            album = Album("spotify:album:a", "Album", releaseDate = date),
            artists = listOf(Artist("spotify:artist:a", "Artist")), isrc = "USABC2400001",
            albumOrderNumber = 3, playlistAddedDate = date, releaseDate = date)
        val loaded = Track(original.id, original.title, duration = 0,
            album = Album("spotify:album:a", "Album"), albumOrderNumber = 0)
        val result = AdvancedMetadata.mergeTrack(loaded, original)
        assertEquals(original.id, result.id)
        assertEquals(original.title, result.title)
        assertEquals(original.duration, result.duration)
        assertEquals(original.isrc, result.isrc)
        assertEquals(original.albumOrderNumber, result.albumOrderNumber)
        assertEquals(original.artists, result.artists)
        assertEquals(date, result.releaseDate)
        assertEquals(date, result.playlistAddedDate)
        assertEquals(date, result.album?.releaseDate)
        assertTrue(result.streamables.isEmpty())
    }

    @Test fun otherRecordingsAndAlbumsAreNotMixed() {
        val old = Track("spotify:track:a", "Original", isrc = "USABC2400001")
        val new = Track("spotify:track:b", "Remix")
        assertSame(new, AdvancedMetadata.mergeTrack(new, old))
        val date = AdvancedMetadata.releaseDate(2024, 1, 4)
        val original = old.copy(album = Album("spotify:album:a", "A", releaseDate = date), releaseDate = date)
        val loaded = old.copy(album = Album("spotify:album:b", "B"), isrc = null)
        val result = AdvancedMetadata.mergeTrack(loaded, original)
        assertEquals("spotify:album:b", result.album?.id)
        assertNull(result.releaseDate)
    }

    @Test fun cacheConfirmationIsLocalized() {
        val key = "Metadata cache cleared successfully."
        assertEquals("Cache metadati svuotata con successo.", HomeCustomizationLabels.text(key, Locale.ITALY))
        for (tag in listOf("it", "fr", "es", "de", "pt", "ru", "pl", "tr", "ja", "zh", "ko", "ar"))
            assertNotEquals(key, HomeCustomizationLabels.text(key, Locale.forLanguageTag(tag)))
        assertEquals(key, HomeCustomizationLabels.text(key, Locale.ENGLISH))
    }
}

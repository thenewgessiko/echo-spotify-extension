package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.common.models.Album
import dev.brahmkshatriya.echo.common.models.Artist
import dev.brahmkshatriya.echo.common.models.Date
import dev.brahmkshatriya.echo.common.models.Track
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/** Enrich only the metadata already returned. Never resolve a different recording by title. */
internal object AdvancedMetadata {
    private val isrcPattern = Regex("[A-Z]{2}[A-Z0-9]{3}[0-9]{7}")
    private val isoPattern = Regex("""(\d{4})(?:-(\d{2})(?:-(\d{2})(?:T(?:[01]\d|2[0-3]):[0-5]\d:[0-5]\d(?:\.\d{1,9})?(?:Z|[+-]\d{2}:\d{2}))?)?)?""")

    fun isrc(value: String?): String? = value?.trim()?.replace("-", "")
        ?.uppercase(Locale.ROOT)?.takeIf(isrcPattern::matches)

    fun selectIsrc(values: List<Pair<String, String>>): String? = values.asSequence()
        .filter { it.first.equals("isrc", ignoreCase = true) }
        .mapNotNull { isrc(it.second) }.distinct().toList().singleOrNull()

    fun positive(value: Long?): Long? = value?.takeIf { it > 0L }

    // Echo's Date is an epoch-based representation of a local calendar day. A partial
    // date uses the first day/month, as in the original host Date(year, month, day).
    // Do not turn malformed/missing dates into January 1970 or shift UTC midnight.
    fun releaseDate(year: Int?, month: Int? = null, day: Int? = null): Date? {
        if (year == null || year !in 1..9999 || (day != null && month == null)) return null
        if (month != null && month !in 1..12) return null
        if (day != null && day !in 1..31) return null
        val calendar = GregorianCalendar(TimeZone.getDefault(), Locale.ROOT).apply {
            isLenient = false
            clear()
            set(year, (month ?: 1) - 1, day ?: 1, 0, 0, 0)
        }
        return try { Date(calendar.timeInMillis) } catch (_: IllegalArgumentException) { null }
    }

    fun releaseDate(iso: String?, precision: String?, explicitYear: Int?): Date? {
        val match = iso?.let(isoPattern::matchEntire)
        if (match != null) {
            val y = match.groupValues[1].toInt()
            val m = match.groupValues[2].toIntOrNull()
            val d = match.groupValues[3].toIntOrNull()
            if (releaseDate(y, m, d) != null) return when (precision?.uppercase(Locale.ROOT)) {
                "YEAR" -> releaseDate(y)
                "MONTH" -> releaseDate(y, m)
                else -> releaseDate(y, m, d)
            }
        }
        return releaseDate(explicitYear)
    }

    /** Keep source order; never collapse different artist IDs with the same name. */
    fun mergeArtists(primary: List<Artist>, additional: List<Artist>): List<Artist> {
        val byId = linkedMapOf<String, Artist>()
        for (artist in primary + additional) {
            if (artist.id.isBlank() || artist.name.isBlank()) continue
            val existing = byId[artist.id]
            byId[artist.id] = if (existing == null) artist else existing.copy(
                cover = existing.cover ?: artist.cover,
                background = existing.background ?: artist.background,
                bio = existing.bio ?: artist.bio,
                subtitle = existing.subtitle ?: artist.subtitle,
                extras = artist.extras + existing.extras,
            )
        }
        return byId.values.toList()
    }

    fun mergeAlbum(primary: Album?, additional: Album?): Album? {
        if (primary == null) return additional
        if (additional == null || primary.id != additional.id) return primary
        return primary.copy(
            cover = primary.cover ?: additional.cover,
            background = primary.background ?: additional.background,
            artists = mergeArtists(primary.artists, additional.artists),
            type = primary.type ?: additional.type,
            releaseDate = primary.releaseDate ?: additional.releaseDate,
            label = primary.label?.takeIf(String::isNotBlank) ?: additional.label,
            description = primary.description?.takeIf(String::isNotBlank) ?: additional.description,
            trackCount = positive(primary.trackCount) ?: positive(additional.trackCount),
            duration = positive(primary.duration) ?: positive(additional.duration),
            extras = additional.extras + primary.extras,
        )
    }

    /** Preserve original relinking behavior, but never mix metadata across distinct IDs. */
    fun mergeTrack(loaded: Track, original: Track): Track {
        if (loaded.id != original.id) return loaded
        val album = mergeAlbum(loaded.album, original.album)
        val loadedAlbum = loaded.album
        val originalAlbum = original.album
        val sameAlbum = loadedAlbum == null || originalAlbum == null || loadedAlbum.id == originalAlbum.id
        return loaded.copy(
            title = loaded.title.ifBlank { original.title },
            cover = loaded.cover ?: original.cover,
            background = loaded.background ?: original.background,
            artists = mergeArtists(loaded.artists, original.artists),
            album = album,
            duration = positive(loaded.duration) ?: positive(original.duration),
            albumOrderNumber = positive(loaded.albumOrderNumber) ?: positive(original.albumOrderNumber),
            albumDiscNumber = positive(loaded.albumDiscNumber) ?: positive(original.albumDiscNumber),
            isrc = isrc(loaded.isrc) ?: isrc(original.isrc),
            releaseDate = loaded.releaseDate ?: album?.releaseDate ?: original.releaseDate.takeIf { sameAlbum },
            playlistAddedDate = loaded.playlistAddedDate ?: original.playlistAddedDate,
            plays = loaded.plays ?: original.plays,
            description = loaded.description?.takeIf(String::isNotBlank) ?: original.description,
            extras = original.extras + loaded.extras,
        )
    }
}

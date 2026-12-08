package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import dev.brahmkshatriya.echo.extension.spotify.models.Item
import dev.brahmkshatriya.echo.extension.spotify.models.Sections
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Weekly local presentation and discovery of the account's own Spotify Release Radar. */
internal object FridayReleaseCards {
    const val RADAR_CATEGORY_ID = "thenewgessiko:spotify:release_radar"
    private val playlistUri = Regex("spotify:playlist:[A-Za-z0-9]{22}")
    // Exact titles from the DEV 11 discovery, plus the Arabic localized name.
    private val radarNames = setOf(
        "release radar", "radar delle uscite", "radar des sorties", "radar de novedades",
        "release radar – deine neuerscheinungen", "radar de lançamentos", "радар новинок",
        "radar premier", "yeni çıkanlar radarı", "リリースレーダー", "新歌雷达", "릴리스 레이더",
        "رادار الإصدارات", "radar de novidades", "radar ultime uscite", "radar delle nuove uscite",
        "release radar - deine neuerscheinungen", "新歌雷達", "リリース・レーダー"
    ).map(NewMusicFriday::normalizeLabel).toSet()
    data class Colors(val friday: String, val radar: String)
    private val palettes = listOf(
        Colors("#1DB954", "#7657A4"), Colors("#565CA0", "#A15B78"),
        Colors("#B57936", "#367E9C"), Colors("#A74979", "#298B74"),
        Colors("#356DAA", "#BB663C"), Colors("#7753AF", "#4A8B5C")
    )

    /** Local calendar date, not elapsed 7x24 hours: DST cannot shift the Friday boundary. */
    fun week(now: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): Long {
        val local = Calendar.getInstance(zone).apply { timeInMillis = now }
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }
        val day = Math.floorDiv(utc.timeInMillis, 86_400_000L)
        // 1970-01-02 was a Friday. Use a continuous index across year boundaries.
        return Math.floorDiv(day - 1L, 7L)
    }

    fun colors(now: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): Colors =
        palettes[Math.floorMod(week(now, zone), palettes.size.toLong()).toInt()]

    private fun official(item: Item.Playlist): Boolean {
        val owner = item.ownerV2?.data
        return (owner?.uri == "spotify:user:spotify" || owner?.username == "spotify" || owner?.id == "spotify") &&
            playlistUri.matches(item.uri.orEmpty())
    }

    private fun candidates(vararg sections: Sections?): List<Item.Playlist> = sections.asSequence()
        .flatMap { it?.items.orEmpty().asSequence() }
        .flatMap { it.sectionItems?.items.orEmpty().asSequence() }
        .mapNotNull { it.content.data as? Item.Playlist }.toList()

    private fun normalized(s: String?) = s.orEmpty().trim().lowercase(Locale.ROOT)

    data class Radar(val uri: String, val title: String)

    private fun findRadarEntry(vararg sections: Sections?): Radar? = candidates(*sections)
        .firstNotNullOfOrNull { item ->
            val uri = item.uri ?: return@firstNotNullOfOrNull null
            val title = item.name ?: return@firstNotNullOfOrNull null
            if (official(item) && NewMusicFriday.normalizeLabel(title) in radarNames) Radar(uri, title) else null
        }

    fun findRadar(vararg sections: Sections?): String? = findRadarEntry(*sections)?.uri

    // Preserve the server's display name exactly; normalization is for matching only.
    private fun encodeRadar(radar: Radar): ByteArray = "${radar.uri}\n${radar.title}".toByteArray(Charsets.UTF_8)
    private fun decodeRadar(value: String): Radar? {
        val parts = value.split('\n', limit = 2)
        if (parts.size != 2 || !playlistUri.matches(parts[0]) ||
            NewMusicFriday.normalizeLabel(parts[1]) !in radarNames) return null
        return Radar(parts[0], parts[1])
    }

    private val global = NewMusicFriday.playlists.last()
    private val italy = NewMusicFriday.playlists.first()
    private fun marketNames(country: String?): Set<String> {
        val code = country.orEmpty().uppercase(Locale.ROOT)
        if (code !in Locale.getISOCountries()) return emptySet()
        val region = Locale("", code)
        val languages = listOf("en", "it", "pt", "es", "fr", "de", "nl", "pl", "ja", "ko", "zh", "tr", "sv", "ar", "ru")
        val aliases = when (code) {
            "GB" -> listOf("UK", "UK & Ireland", "UK and Ireland")
            "IE" -> listOf("UK & Ireland", "UK and Ireland")
            "US" -> listOf("US", "USA")
            "AU", "NZ" -> listOf("AU & NZ", "Australia & New Zealand")
            else -> emptyList()
        }
        return (languages.map { region.getDisplayCountry(Locale.forLanguageTag(it)) } + aliases + code)
            .map(::normalized).filter { it.isNotBlank() }.toSet()
    }

    fun regionalQuery(country: String?): String? {
        val code = country.orEmpty().uppercase(Locale.ROOT)
        if (code !in Locale.getISOCountries()) return null
        val language = when (code) {
            "BR", "PT" -> "pt"
            "FR" -> "fr"
            "DE", "AT" -> "de"
            "ES", "MX", "AR", "CL", "CO", "PE" -> "es"
            "IT" -> "it"
            "GB" -> return "New Music Friday UK"
            "US" -> return "New Music Friday US"
            else -> "en"
        }
        return "New Music Friday ${Locale("", code).getDisplayCountry(Locale.forLanguageTag(language))}"
    }

    fun findRegional(country: String?, items: List<Item.Playlist>): NewMusicFriday.EditorialPlaylist? {
        val names = marketNames(country)
        return items.firstNotNullOfOrNull { item ->
            val uri = item.uri ?: return@firstNotNullOfOrNull null
            val title = item.name ?: return@firstNotNullOfOrNull null
            val name = normalized(title)
            if (!official(item) || uri == global.uri || !name.startsWith("new music friday ") ||
                name.removePrefix("new music friday ").trim() !in names) null
            else NewMusicFriday.EditorialPlaylist(uri, title)
        }
    }

    fun selectEditorial(country: String?, items: List<Item.Playlist>): List<NewMusicFriday.EditorialPlaylist> =
        listOfNotNull(findRegional(country, items) ?: italy.takeIf { country.equals("IT", true) }, global).distinctBy { it.uri }

    /** Read account market only on entering the Friday category; no device locale inference. */
    suspend fun resolveEditorial(
        music: Sections?, home: Sections?,
        country: suspend () -> String?,
        browse: suspend () -> Sections?,
        search: suspend (String) -> List<Item.Playlist>,
    ): List<NewMusicFriday.EditorialPlaylist> {
        val market = NewMusicFridayArtwork.optionalRead(4_000L, country)
        val query = regionalQuery(market) ?: return listOf(global)
        val initial = candidates(music, home)
        if (findRegional(market, initial) != null || market.equals("IT", true)) return selectEditorial(market, initial)
        val fromBrowse = initial + candidates(NewMusicFridayArtwork.optionalRead(4_500L, browse))
        if (findRegional(market, fromBrowse) != null) return selectEditorial(market, fromBrowse)
        val searched = NewMusicFridayArtwork.optionalRead(4_000L) { search(query) }.orEmpty()
        return selectEditorial(market, fromBrowse + searched)
    }

    fun isReadOnlyRelease(item: Item.Playlist): Boolean = official(item) &&
        (NewMusicFriday.normalizeLabel(item.name) in radarNames || normalized(item.name) == "new music friday" ||
            normalized(item.name).startsWith("new music friday "))

    /** Prefer the account's live Home/Music response; never search public playlists by name. */
    suspend fun resolveRadar(
        cache: SpotifyMetadataCache,
        music: Sections?,
        home: Sections?,
        browse: suspend () -> Sections?,
    ): Radar? {
        val key = SpotifyMetadataCache.Key("Release Radar discovery", Locale.getDefault().toLanguageTag(), "account-home-v2")
        val lookup = cache.lookup(key)
        findRadarEntry(music, home)?.let { radar ->
            cache.put(lookup.ticket, encodeRadar(radar), 120_000L)
            return radar
        }
        lookup.bytes?.toString(Charsets.UTF_8)?.let { cached ->
            if (cached == "-") return null
            decodeRadar(cached)?.let { return it }
            cache.discard(lookup.ticket)
        }
        val page = NewMusicFridayArtwork.optionalRead(4_500L, browse) ?: return null
        val radar = findRadarEntry(page)
        // Short negative cache only for a successful response with no matching playlist.
        cache.put(lookup.ticket, radar?.let(::encodeRadar) ?: "-".toByteArray(Charsets.UTF_8), if (radar == null) 30_000L else 120_000L)
        return radar
    }
}

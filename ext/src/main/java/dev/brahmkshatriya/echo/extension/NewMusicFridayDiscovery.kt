package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.SpotifyMetadataCache
import dev.brahmkshatriya.echo.extension.spotify.models.Item
import dev.brahmkshatriya.echo.extension.spotify.models.Sections
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale

/** Discover only official playlists actually returned for this Spotify session. */
internal object NewMusicFridayDiscovery {
    const val GLOBAL = "spotify:playlist:37i9dQZF1DX4JAvHpjipBk"
    private val playlistUri = Regex("spotify:playlist:[A-Za-z0-9]{22}")
    private val radarNames = setOf("release radar", "radar delle uscite", "radar des sorties", "radar de novedades", "release radar – deine neuerscheinungen", "radar de lançamentos", "радар новинок", "radar premier", "yeni çıkanlar radarı", "リリースレーダー", "新歌雷达", "릴리스 레이더")
    data class Entry(val uri: String, val title: String, val art: NewMusicFridayArtwork.Card? = null)
    data class Selection(val friday: Entry, val radar: Entry? = null)
    private fun normalized(s: String?) = s.orEmpty().trim().lowercase(Locale.ROOT)
    private fun safeTitle(s: String) = s.replace(Regex("[\\r\\n\\t]"), " ").take(160)
    fun isEditorial(item: Item.Playlist): Boolean {
        val owner = item.ownerV2?.data
        val official = owner?.uri == "spotify:user:spotify" || owner?.username == "spotify" || owner?.id == "spotify"
        val title = normalized(item.name)
        return official && playlistUri.matches(item.uri.orEmpty()) &&
            (title == "new music friday" || title.startsWith("new music friday ") || title in radarNames)
    }
    private fun entry(item: Item.Playlist): Entry? {
        if (!isEditorial(item)) return null
        val uri = item.uri ?: return null
        val title = item.name ?: return null
        val art = item.images?.items.orEmpty().firstNotNullOfOrNull {
            NewMusicFridayArtwork.card(it, it.extractedColors?.colorDark?.hex)
        }
        return Entry(uri, safeTitle(title), art)
    }
    private fun candidates(sections: Sections?): List<Entry> = sections?.items.orEmpty()
        .flatMap { it.sectionItems?.items.orEmpty() }
        .mapNotNull { (it.content.data as? Item.Playlist)?.let(::entry) }
    private fun marketNames(country: String?): Set<String> {
        val code = country.orEmpty().uppercase(Locale.ROOT)
        if (code !in Locale.getISOCountries()) return emptySet()
        val region = Locale("", code)
        val languages = listOf(Locale.ENGLISH, Locale.getDefault(), Locale.ITALIAN, Locale.FRENCH, Locale.GERMAN,
            Locale.forLanguageTag("es"), Locale.forLanguageTag("pt"), Locale.forLanguageTag("nl"),
            Locale.forLanguageTag("pl"), Locale.JAPANESE, Locale.KOREAN, Locale.CHINESE,
            Locale.forLanguageTag("tr"), Locale.forLanguageTag("sv"), Locale.forLanguageTag("ar"))
        val aliases = when (code) {
            "GB" -> listOf("UK", "United Kingdom", "UK & Ireland", "UK and Ireland")
            "IE" -> listOf("Ireland", "UK & Ireland", "UK and Ireland")
            "US" -> listOf("US", "USA", "United States")
            "AU" -> listOf("Australia", "AU & NZ", "Australia & New Zealand")
            "NZ" -> listOf("New Zealand", "AU & NZ", "Australia & New Zealand")
            else -> emptyList()
        }
        return (languages.map { region.getDisplayCountry(it) } + aliases + code).map(::normalized).filter { it.isNotBlank() }.toSet()
    }
    fun select(country: String?, vararg sections: Sections?): Selection {
        val all = sections.flatMap(::candidates).distinctBy { it.uri }
        val market = marketNames(country)
        val regional = all.firstOrNull {
            val name = normalized(it.title)
            it.uri != GLOBAL && name.startsWith("new music friday ") && name.removePrefix("new music friday ").trim() in market
        }
        // An unsuffixed non-global editorial playlist returned by the account's own feed
        // is a candidate, not an assertion that Spotify guarantees its market.
        val generic = all.firstOrNull { it.uri != GLOBAL && normalized(it.title) == "new music friday" }
        val global = all.firstOrNull { it.uri == GLOBAL } ?: Entry(GLOBAL, "New Music Friday")
        val radar = all.firstOrNull { normalized(it.title) in radarNames }
        return Selection(regional ?: generic ?: global, radar)
    }
    private fun encode(entry: Entry): String = listOf(entry.uri, safeTitle(entry.title), entry.art?.url.orEmpty(), entry.art?.color.orEmpty()).joinToString("\t")
    private fun decode(line: String): Entry? {
        val parts = line.split('\t', limit = 4)
        if (parts.size != 4 || !playlistUri.matches(parts[0]) || parts[1].isBlank()) return null
        val url = NewMusicFridayArtwork.officialUrl(parts[2])
        val color = parts[3].takeIf { Regex("#[0-9a-fA-F]{6}").matches(it) }
        return Entry(parts[0], parts[1], url?.let { NewMusicFridayArtwork.Card(it, color) })
    }
    suspend fun resolve(
        cache: SpotifyMetadataCache,
        home: Sections?,
        music: Sections?,
        country: suspend () -> String?,
        browse: suspend () -> Sections?,
        loadPlaylist: suspend (String) -> Item.Playlist?,
    ): Selection {
        val key = SpotifyMetadataCache.Key("Friday account selection", Locale.getDefault().toLanguageTag(), "account-new-releases")
        val lookup = cache.lookup(key)
        lookup.bytes?.toString(Charsets.UTF_8)?.split('\n', limit = 2)?.let { lines ->
            decode(lines[0])?.let { return Selection(it, lines.getOrNull(1)?.let(::decode)) }
            cache.discard(lookup.ticket)
        }
        val (market, page) = coroutineScope {
            val c = async { NewMusicFridayArtwork.optionalRead(4_000L, country) }
            val p = async { NewMusicFridayArtwork.optionalRead(4_500L, browse) }
            c.await() to p.await()
        }
        val selection = select(market, music, home, page)
        val friday = if (selection.friday.art != null) selection.friday else {
            val fetched = NewMusicFridayArtwork.optionalRead(4_000L) { loadPlaylist(selection.friday.uri) }
            val art = fetched?.takeIf { it.uri == selection.friday.uri }?.images?.items.orEmpty().firstNotNullOfOrNull {
                NewMusicFridayArtwork.card(it, it.extractedColors?.colorDark?.hex)
            }
            selection.friday.copy(art = art)
        }
        val result = selection.copy(friday = friday)
        // Cache only successful cover lookups, and never cache for more than two minutes.
        if (friday.art != null) cache.put(lookup.ticket, (encode(friday) + "\n" + (result.radar?.let(::encode) ?: "")).toByteArray(Charsets.UTF_8), 120_000L)
        return result
    }
    /** Blue/violet accent derived from Spotify's cover color, without changing the app renderer. */
    fun accent(color: String?): String {
        val base = 0x5043B8
        val rgb = color?.takeIf { Regex("#[0-9a-fA-F]{6}").matches(it) }?.substring(1)?.toIntOrNull(16) ?: base
        fun mix(shift: Int) = (((base shr shift) and 255) * 3 + ((rgb shr shift) and 255)) / 4
        return String.format(Locale.ROOT, "#%02X%02X%02X", mix(16), mix(8), mix(0))
    }
}

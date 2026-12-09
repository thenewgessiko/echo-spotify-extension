package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.common.helpers.Page
import dev.brahmkshatriya.echo.common.helpers.PagedData
import dev.brahmkshatriya.echo.common.models.Album
import dev.brahmkshatriya.echo.common.models.Artist
import dev.brahmkshatriya.echo.common.models.Date
import dev.brahmkshatriya.echo.common.models.EchoMediaItem
import dev.brahmkshatriya.echo.common.models.Feed
import dev.brahmkshatriya.echo.common.models.Feed.Companion.toFeed
import dev.brahmkshatriya.echo.common.models.ImageHolder
import dev.brahmkshatriya.echo.common.models.ImageHolder.Companion.toImageHolder
import dev.brahmkshatriya.echo.common.models.Playlist
import dev.brahmkshatriya.echo.common.models.Radio
import dev.brahmkshatriya.echo.common.models.Shelf
import dev.brahmkshatriya.echo.common.models.Streamable
import dev.brahmkshatriya.echo.common.models.Tab
import dev.brahmkshatriya.echo.common.models.Track
import dev.brahmkshatriya.echo.common.models.User
import dev.brahmkshatriya.echo.extension.spotify.AudioFormat
import dev.brahmkshatriya.echo.extension.spotify.Base62
import dev.brahmkshatriya.echo.extension.spotify.Queries
import dev.brahmkshatriya.echo.extension.spotify.models.Albums
import dev.brahmkshatriya.echo.extension.spotify.models.Artists
import dev.brahmkshatriya.echo.extension.spotify.models.Artwork
import dev.brahmkshatriya.echo.extension.spotify.models.HomeFeed
import dev.brahmkshatriya.echo.extension.spotify.models.IAlbum
import dev.brahmkshatriya.echo.extension.spotify.models.IArtist
import dev.brahmkshatriya.echo.extension.spotify.models.ITrack
import dev.brahmkshatriya.echo.extension.spotify.models.Item
import dev.brahmkshatriya.echo.extension.spotify.models.Item.Wrapper
import dev.brahmkshatriya.echo.extension.spotify.models.ItemsV2
import dev.brahmkshatriya.echo.extension.spotify.models.LibraryV3
import dev.brahmkshatriya.echo.extension.spotify.models.ProfileAttributes
import dev.brahmkshatriya.echo.extension.spotify.models.Releases
import dev.brahmkshatriya.echo.extension.spotify.models.SearchDesktop
import dev.brahmkshatriya.echo.extension.spotify.models.Sections
import dev.brahmkshatriya.echo.extension.spotify.models.Sections.ItemsItem
import dev.brahmkshatriya.echo.extension.spotify.models.Sections.SectionItem
import dev.brahmkshatriya.echo.extension.spotify.models.TracksV2
import dev.brahmkshatriya.echo.extension.spotify.models.UserFollowers
import dev.brahmkshatriya.echo.extension.spotify.models.UserProfileView
import spotify.extendedmetadata.audiofiles.AudioFilesExtensionProto.AudioFilesExtensionResponse
import spotify.extendedmetadata.metadata.ExtendedMetadataProto
import spotify.extendedmetadata.metadata.ExtendedMetadataProto.AudioFile.Format
import spotify.extendedmetadata.metadata.ExtendedMetadataProto.BatchedExtensionResponse
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil


fun List<HomeFeed.Chip>.toTabs() = mapNotNull {
    val id = it.id ?: return@mapNotNull null
    val label = it.label?.transformedLabel ?: return@mapNotNull null
    Tab(id, Localization.label(label))
}

fun HomeFeed.Home.toShelves(
    queries: Queries, cropCovers: Boolean, homeFilter: HomeContentFilter? = null
): List<Shelf> {
    return sectionContainer?.sections?.toShelves(
        queries, cropCovers, greeting?.transformedLabel ?: Localization.text("What's on your mind?"),
        homeFilter = homeFilter
    ).orEmpty()
}

fun Sections.toShelves(
    queries: Queries,
    cropCovers: Boolean,
    emptyTitle: String? = null,
    token: String? = null,
    homeFilter: HomeContentFilter? = null,
): List<Shelf> {
    return items?.mapNotNull { item ->
        item.data ?: return@mapNotNull null
        val typename = item.data.typename
        if (homeFilter?.hideSection(typename, item.sectionItems, item.data.title?.transformedLabel) == true) return@mapNotNull null
        val visibleItems = homeFilter?.visibleItems(item.sectionItems?.items) ?: item.sectionItems?.items
        if (typename == "BrowseRelatedSectionData")
            return@mapNotNull item.toCategory(queries, cropCovers)

        val uri = item.uri ?: return@mapNotNull null
        val title = item.data.title?.transformedLabel ?: emptyTitle ?: ""
        val subtitle = item.data.subtitle?.transformedLabel
        when (typename) {
            "BrowseGenericSectionData" ->
                Shelf.Lists.Items(
                    id = uri,
                    title = title,
                    subtitle = subtitle,
                    list = visibleItems?.mapNotNull { it.content.toMediaItem(cropCovers) }.orEmpty(),
                )

            "HomeGenericSectionData", "HomeSpotlightSectionData" ->
                Shelf.Lists.Items(
                    id = uri,
                    title = title,
                    subtitle = subtitle,
                    list = visibleItems?.mapNotNull { it.content.toMediaItem(cropCovers) }.orEmpty(),
                    more = if ((item.sectionItems?.totalCount ?: 0) > 3) paged<Shelf> { offset ->
                        val sectionItem = queries.homeSection(uri, token, offset).json
                            .data.homeSections.sections.firstOrNull()?.sectionItems
                        val next = sectionItem?.pagingInfo?.nextOffset
                        val pageItems = homeFilter?.visibleItems(sectionItem?.items) ?: sectionItem?.items
                        val shelves = pageItems?.mapNotNull {
                            it.content.toMediaItem(cropCovers)?.toShelf()
                        }.orEmpty()
                        shelves to next
                    }.toFeed() else null
                )

            "BrowseGridSectionData" -> {
                Shelf.Lists.Categories(
                    id = uri,
                    title = title,
                    subtitle = subtitle,
                    list = item.sectionItems?.items?.mapNotNull {
                        it.toBrowseCategory(queries, cropCovers)
                    }.orEmpty(),
                    type = Shelf.Lists.Type.Grid
                )
            }

            "HomeShortsSectionData" -> Shelf.Lists.Items(
                id = uri,
                title = title,
                subtitle = subtitle,
                list = visibleItems?.mapNotNull { it.content.toMediaItem(cropCovers) }.orEmpty(),
                type = Shelf.Lists.Type.Grid
            )

            "HomeFeedBaselineSectionData" -> item.sectionItems?.items
                ?.firstOrNull()?.content?.data
                ?.takeIf { homeFilter?.allows(it) != false }
                ?.toMediaItem(cropCovers)?.toShelf()

            "HomePromotionSectionData" -> null
            else -> null
        }
    }.orEmpty()
}

private fun SectionItem.toCategory(api: Queries, cropCovers: Boolean): Shelf.Category? {
    val item = sectionItems?.items?.firstOrNull() ?: return null
    return item.toBrowseCategory(api, cropCovers)
}

fun ITrack.toTrack(
    cropCovers: Boolean,
    a: Album? = null,
    url: String? = null,
    added: Date? = null,
): Track? {
    val album = AdvancedMetadata.mergeAlbum(albumOfTrack?.toAlbum(cropCovers, name), a)
    return Track(
        id = uri ?: url ?: return null,
        title = name ?: return null,
        cover = album?.cover,
        artists = AdvancedMetadata.mergeArtists(artists.toArtists(null, cropCovers),
            firstArtist.toArtists(null, cropCovers) + otherArtists.toArtists(null, cropCovers)),
        album = album,
        isExplicit = contentRating?.isExplicit() ?: false,
        duration = AdvancedMetadata.positive(duration?.totalMilliseconds)
            ?: AdvancedMetadata.positive(trackDuration?.totalMilliseconds),
        albumOrderNumber = AdvancedMetadata.positive(trackNumber),
        plays = playcount?.toLong(),
        releaseDate = album?.releaseDate,
        playlistAddedDate = added
    )
}

fun Item.Playlist.toPlaylist(cropCovers: Boolean): Playlist? {
    val desc = description?.removeHtml()?.ifEmpty { null }
    return Playlist(
        id = uri ?: return null,
        title = name ?: return null,
        isEditable = false,
        description = desc,
        subtitle = ownerV2?.data?.name,
        cover = images?.items?.firstOrNull()?.toImageHolder(cropCovers),
        authors = listOfNotNull(ownerV2?.data?.toMediaItem(cropCovers) as? Artist),
        trackCount = content?.totalCount,
        duration = content?.toDuration(),
        creationDate = content?.items?.map { it.addedAt?.toDate() }?.maxByOrNull { it ?: Date(0) }
    )
}

private fun Item.Playlist.Content.toDuration(): Long? {
    val items = items ?: return null
    val average = items.run {
        sumOf { it.itemV2?.data?.trackDuration?.totalMilliseconds ?: 0 }.toDouble() / items.size
    }
    val count = totalCount ?: return null
    return (average * count).toLong()
}

fun Item.PseudoPlaylist.toPlaylist(cropCovers: Boolean): Playlist? {
    return Playlist(
        id = uri ?: return null,
        title = name ?: return null,
        isEditable = true,
        cover = image?.toImageHolder(cropCovers),
        trackCount = count
    )
}

fun Item.Playlist.toRadio(cropCovers: Boolean): Radio? {
    return Radio(
        id = uri ?: return null,
        title = name ?: return null,
        subtitle = description?.removeHtml(),
        cover = images?.items?.firstOrNull()?.toImageHolder(cropCovers)
    )
}

fun IAlbum.toAlbum(cropCovers: Boolean, n: String? = null): Album? {
    return Album(
        id = uri ?: return null,
        title = name ?: n ?: return null,
        subtitle = date?.year?.toString(),
        artists = artists.toArtists(null, cropCovers),
        cover = coverArt?.toImageHolder(cropCovers),
        trackCount = tracksV2?.totalCount,
        duration = tracksV2?.toDuration(),
        releaseDate = date?.toDate(),
        description = buildString {
            if (!courtesyLine.isNullOrBlank()) appendLine(courtesyLine)
            copyright?.items?.forEach {
                appendLine(it.text)
            }
        },
        label = label
    )
}

fun TracksV2.toDuration(): Long? {
    val average = items?.run {
        sumOf { it.track?.duration?.totalMilliseconds ?: 0 }.toDouble() / items.size
    } ?: return null
    val count = totalCount ?: return null
    return (average * count).toLong()
}

fun dev.brahmkshatriya.echo.extension.spotify.models.Date.toDate(): Date? =
    AdvancedMetadata.releaseDate(isoString, precision, year)

private val dateFormatNoMillis = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
}
private val dateFormatMillis = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
}

private fun String.toDate(precision: String? = null): Date {
    val targetTime = runCatching { dateFormatNoMillis.get()!!.parse(this) }.getOrElse {
        runCatching { dateFormatMillis.get()!!.parse(this@toDate) }.getOrNull()
    } ?: return Date(0)
    val calendar = Calendar.getInstance().apply { time = targetTime }
    val year = calendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH) + 1
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    if (precision == "YEAR") return Date(year)
    if (precision == "MONTH") return Date(year, month)
    return Date(year, month, day)
}

fun IArtist.toArtist(type: String? = null, cropCovers: Boolean): Artist? {
    return Artist(
        id = uri ?: return null,
        name = profile?.name ?: return null,
        cover = visuals?.avatarImage?.toImageHolder(cropCovers),
        subtitle = type,
        bio = profile?.biography?.text?.removeHtml(),
        extras = mapOf(
            "followers" to stats?.followers.toString()
        )
    )
}

fun Artists?.toArtists(subtitle: String? = null, cropCovers: Boolean) =
    this?.items?.mapNotNull { it.toArtist(subtitle, cropCovers) } ?: listOf()

fun Item.Podcast.toAlbum(cropCovers: Boolean): Album? {
    return Album(
        id = uri ?: return null,
        title = name ?: return null,
        type = Album.Type.Show,
        subtitle = Localization.text("Podcast"),
        cover = coverArt?.toImageHolder(cropCovers),
    )
}

fun Item.Audiobook.toAlbum(cropCovers: Boolean): Album? {
    return Album(
        id = uri ?: return null,
        title = name ?: return null,
        type = Album.Type.Book,
        cover = coverArt?.toImageHolder(cropCovers),
        description = description?.removeHtml(),
        subtitle = Localization.text("Audiobook"),
        releaseDate = publishDate?.toDate(),
    )
}

fun Artists.toShelf(
    id: String, title: String, subtitle: String? = null, more: Feed<Shelf>, cropCovers: Boolean,
): Shelf? {
    if (items.isNullOrEmpty()) return null
    return Shelf.Lists.Items(
        id = id,
        title = title,
        subtitle = subtitle,
        list = items.mapNotNull { it.toArtist(subtitle, cropCovers) },
        more = if (items.size > 3) more else null
    )
}

fun Albums.toShelf(id: String, title: String, more: Feed<Shelf>, cropCovers: Boolean): Shelf? {
    if (items.isNullOrEmpty()) return null
    return Shelf.Lists.Items(
        id = id,
        title = title,
        list = items.mapNotNull { it.releases?.items?.firstOrNull()?.toAlbum(cropCovers) },
        more = if (items.size > 3) more else null
    )
}

fun Releases.toShelf(id: String, title: String, more: Feed<Shelf>, cropCovers: Boolean): Shelf? {
    if (items.isNullOrEmpty()) return null
    return Shelf.Lists.Items(
        id = id,
        title = title,
        list = items.mapNotNull { it.toAlbum(cropCovers) },
        more = if (items.size > 3) more else null
    )
}

private fun ItemsV2.toShelf(
    id: String,
    title: String,
    more: Feed<Shelf>,
    cropCovers: Boolean,
): Shelf? {
    if (items.isNullOrEmpty()) return null
    return Shelf.Lists.Items(
        id = id,
        title = title,
        list = items.mapNotNull { it.toMediaItem(cropCovers) },
        more = if (items.size > 3) more else null
    )
}

fun TracksV2.toTrackShelf(id: String, title: String, cropCovers: Boolean): Shelf? {
    if (items.isNullOrEmpty()) return null
    return Shelf.Lists.Tracks(
        id = id,
        title = title,
        list = items.mapNotNull { it.track?.toTrack(cropCovers) }
    )
}

fun pagedItemsV2(
    cropCovers: Boolean, block: suspend (offset: Int) -> ItemsV2,
): PagedData<Shelf> {
    var count = 0L
    return paged { offset ->
        val res = block(offset)
        val items = res.items?.mapNotNull { it.toMediaItem(cropCovers)?.toShelf() } ?: emptyList()
        val total = res.totalCount ?: 0
        count += items.size
        items to if (count < total) count else null
    }
}

fun pagedArtists(
    cropCovers: Boolean, block: suspend (offset: Int) -> Artists,
): PagedData<Shelf> {
    var count = 0L
    return paged { offset ->
        val res = block(offset)
        val items =
            res.items?.mapNotNull { it.toArtist(null, cropCovers)?.toShelf() } ?: emptyList()
        val total = res.totalCount ?: 0
        count += items.size
        items to if (count < total) count else null
    }
}

fun pagedAlbums(
    cropCovers: Boolean, block: suspend (offset: Int) -> Albums,
): PagedData<Shelf> {
    var count = 0L
    return paged { offset ->
        val res = block(offset)
        val items = res.items?.mapNotNull {
            it.releases?.items?.firstOrNull()?.toAlbum(cropCovers)
        } ?: emptyList()
        val total = res.totalCount ?: 0
        count += items.size
        items.map { it.toShelf() } to if (count < total) count else null
    }
}

fun IArtist.toShelves(queries: Queries, cropCovers: Boolean): List<Shelf> {
    val uri = uri ?: return emptyList()
    return listOfNotNull(
        discography?.topTracks?.toTrackShelf("${uri}_top_tracks", Localization.text("Top Tracks"), cropCovers),
        discography?.latest?.toAlbum(cropCovers)?.toShelf(),
        discography?.popularReleasesAlbums?.toShelf(
            "${uri}_popular",
            Localization.text("Popular Albums"),
            pagedAlbums(cropCovers) {
                queries.queryArtistDiscographyAll(uri, it)
                    .json.data.artistUnion.discography?.all ?: Albums(null, null)
            }.toFeed(),
            cropCovers
        ),
        relatedContent?.featuringV2?.toShelf(
            "${uri}_featuring",
            Localization.featuring(profile?.name),
            pagedItemsV2(cropCovers) {
                queries.queryArtistFeaturing(uri, it)
                    .json.data.artistUnion.relatedContent?.featuringV2 ?: ItemsV2(null, null)
            }.toFeed(),
            cropCovers
        ),
        discography?.albums?.toShelf(
            "${uri}_albums",
            Localization.text("Albums"),
            pagedAlbums(cropCovers) {
                queries.queryArtistDiscographyAlbums(uri, it)
                    .json.data.artistUnion.discography?.albums ?: Albums(null, null)
            }.toFeed(),
            cropCovers
        ),
        discography?.singles?.toShelf(
            "${uri}_singles",
            Localization.text("Singles"),
            pagedAlbums(cropCovers) {
                queries.queryArtistDiscographySingles(uri, it)
                    .json.data.artistUnion.discography?.singles ?: Albums(null, null)
            }.toFeed(),
            cropCovers
        ),
        discography?.compilations?.toShelf(
            "${uri}_compilations",
            Localization.text("Compilations"),
            pagedAlbums(cropCovers) {
                queries.queryArtistDiscographyCompilations(uri, it)
                    .json.data.artistUnion.discography?.compilations ?: Albums(null, null)
            }.toFeed(),
            cropCovers
        ),
        profile?.playlistsV2?.toShelf(
            "${uri}_playlists",
            Localization.text("Playlists"),
            pagedItemsV2(cropCovers) {
                queries.queryArtistPlaylists(uri, it)
                    .json.data.artistUnion.profile?.playlistsV2 ?: ItemsV2(null, null)
            }.toFeed(),
            cropCovers
        ),
        relatedContent?.appearsOn?.toShelf(
            "${uri}_appears_on",
            Localization.text("Appears On"),
            pagedAlbums(cropCovers) {
                queries.queryArtistAppearsOn(uri, it)
                    .json.data.artistUnion.relatedContent?.appearsOn ?: Albums(null, null)
            }.toFeed(),
            cropCovers
        ),
        relatedContent?.discoveredOnV2?.toShelf(
            "${uri}_discovered_on",
            Localization.text("Discovered On"),
            pagedItemsV2(cropCovers) {
                queries.queryArtistDiscoveredOn(uri, it)
                    .json.data.artistUnion.relatedContent?.discoveredOnV2 ?: ItemsV2(null, null)
            }.toFeed(),
            cropCovers
        ),
        relatedContent?.relatedArtists?.toShelf(
            "${uri}_related_artists",
            Localization.text("Artist"),
            Localization.text("Artist"),
            pagedArtists(cropCovers) {
                queries.queryArtistRelated(uri, it)
                    .json.data.artistUnion.relatedContent?.relatedArtists ?: Artists(null, null)
            }.toFeed(),
            cropCovers
        )
    )
}

val likedPlaylist: Playlist get() = Playlist(
    "spotify:collection:tracks",
    Localization.text("Liked Songs"),
    true,
    cover = "https://misc.scdn.co/liked-songs/liked-songs-300.png".toImageHolder()
)

fun Wrapper.toMediaItem(cropCovers: Boolean) = when (uri) {
    "spotify:user:@:collection" -> likedPlaylist
    else -> data?.toMediaItem(cropCovers)
}

fun Item.toMediaItem(cropCovers: Boolean): EchoMediaItem? {
    return when (this) {
        is Item.Album -> toAlbum(cropCovers)

        is Item.PreRelease -> Album(
            id = preReleaseContent?.uri ?: return null,
            title = preReleaseContent.name ?: return null,
            type = Album.Type.PreRelease,
            artists = preReleaseContent.artists.toArtists(null, cropCovers),
            cover = preReleaseContent.coverArt?.toImageHolder(cropCovers)
        )

        is Item.PseudoPlaylist -> toPlaylist(cropCovers)

        is Item.Playlist -> toPlaylist(cropCovers)

        is Item.Artist -> toArtist(Localization.text("Artist"), cropCovers)

        is Item.Track -> toTrack(cropCovers)

        is Item.Episode -> Track(
            id = uri ?: return null,
            title = name ?: return null,
            type = Track.Type.Podcast,
            cover = coverArt?.toImageHolder(cropCovers),
            description = description?.removeHtml(),
            album = podcastV2?.data?.toAlbum(cropCovers),
            isExplicit = contentRating?.isExplicit() ?: false,
            duration = duration?.totalMilliseconds,
            releaseDate = releaseDate?.toDate(),
        )

        is Item.Podcast -> toAlbum(cropCovers)

        is Item.Chapter -> Track(
            id = uri ?: return null,
            title = name ?: return null,
            cover = coverArt?.toImageHolder(cropCovers),
            description = description?.removeHtml(),
            album = audiobookV2?.data?.toAlbum(cropCovers),
            isExplicit = contentRating?.isExplicit() ?: false,
            duration = duration?.totalMilliseconds,
        )

        is Item.Audiobook -> toAlbum(cropCovers)

        is Item.User -> Artist(
            id = uri ?: return null,
            name = displayName ?: name ?: username ?: return null,
            subtitle = Localization.text("User"),
            cover = avatar?.toImageHolder(cropCovers)
        )

        is Item.BrowseClientFeature -> null
        is Item.BrowseSectionContainer -> null
        is Item.Genre -> null
        is Item.Folder -> null
        is Item.Merch -> null
        is Item.NotFound -> null
        is Item.RestrictedContent -> null
        is Item.BrowseSpacesHub -> null
        is Item.GenericError -> null
        is Item.DiscoveryFeed -> null
        is Item.PromotionDefaultNative -> null
        is Item.Unknown -> null
    }
}

val htmlRegex = Regex("<[^>]*>")
private fun String?.removeHtml(): String? {
    return this?.replace(htmlRegex, "")
}

private fun Artwork.toImageHolder(cropCovers: Boolean): ImageHolder? {
    return this.sources.sortedBy { it.height }.middleOrNull()?.url?.toImageHolder(crop = cropCovers)
}

private fun <T> List<T>.middleOrNull() = getOrNull(size.ceilDiv(2)) ?: lastOrNull()
private fun Int.ceilDiv(other: Int) = ceil(this.toDouble() / other).toInt()

fun <T : Any> paged(
    load: suspend (offset: Int) -> Pair<List<T>, Long?>,
) = PagedData.Continuous { cont ->
    val offset = cont?.toInt() ?: 0
    val (data, next) = load(offset)
    Page(data, next?.toString())
}

fun ItemsItem.toBrowseCategory(queries: Queries, cropCovers: Boolean): Shelf.Category? {
    val uri = uri
    val item = content.data
    if (item !is Item.BrowseSectionContainer) return null
    val title = item.data?.cardRepresentation?.title?.transformedLabel ?: return null
    return Shelf.Category(
        id = uri,
        title = title,
//        image = item.data.cardRepresentation.artwork?.toImageHolder(),
        backgroundColor = item.data.cardRepresentation.backgroundColor?.hex,
        feed = paged {
            val sections = queries.browsePage(uri, it).json.data.browse.sections
            val next = sections.pagingInfo?.nextOffset
            sections.toShelves(queries, cropCovers) to next
        }.toFeed()
    )
}

fun ProfileAttributes.toUser() = User(
    id = data.me.profile.uri ?: "",
    name = data.me.profile.name ?: "",
    cover = data.me.profile.avatar?.sources?.lastOrNull()?.url?.toImageHolder()
)

private val filteredCategory = listOf("PODCASTS", "AUDIOBOOKS")
fun SearchDesktop.SearchV2.toShelvesAndTabs(
    query: String,
    queries: Queries,
    cropCovers: Boolean,
): Pair<PagedData<Shelf>, List<Tab>> {
    val tabs = listOf(Tab("ALL", Localization.text("All"))) + chipOrder?.items?.mapNotNull { chip ->
        val name = chip.typeName ?: return@mapNotNull null
        Tab(name, Localization.label(name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercaseChar() }))
    }.orEmpty()

    val shelves = listOfNotNull(
        topResultsV2?.itemsV2?.firstOrNull()?.item?.toMediaItem(cropCovers)?.toShelf(),
        tracksV2?.items?.toTrackShelf("${query}_songs", Localization.text("Songs"), cropCovers, query),
        topResultsV2?.featured?.toMediaShelf("${query}_featured", Localization.text("Featured"), cropCovers, query),
        artists?.toMediaShelf("${query}_artists", Localization.text("Artists"), cropCovers, query),
        albumsV2?.toMediaShelf("${query}_albums", Localization.text("Albums"), cropCovers, query),
        playlists?.toMediaShelf("${query}_playlists", Localization.text("Playlists"), cropCovers, query),
        podcasts?.toMediaShelf("${query}_podcasts", Localization.text("Podcasts"), cropCovers, query),
        episodes?.toMediaShelf("${query}_episodes", Localization.text("Episodes"), cropCovers, query),
        users?.toMediaShelf("${query}_users", Localization.text("Users"), cropCovers, query),
        genres?.toCategoryShelf("${query}_genres", Localization.text("Genres"), queries, cropCovers)
    )
    return PagedData.Single { shelves } to tabs.filter { it.id !in filteredCategory }
}

private fun SearchDesktop.SearchItems.toCategoryShelf(
    id: String, title: String, queries: Queries, cropCovers: Boolean,
): Shelf? {
    if (items.isNullOrEmpty()) return null
    val items = items.mapNotNull { it.toGenreCategory(queries, cropCovers) }
    return Shelf.Lists.Categories(
        id = id,
        title = title,
        list = items,
        type = Shelf.Lists.Type.Grid
    )
}

fun SearchDesktop.SearchItems?.toItemShelves(
    cropCovers: Boolean, query: String? = null, prioritize: Boolean = true,
): Pair<List<Shelf>, Long?> {
    if (this == null || items == null) return emptyList<Shelf>() to null
    val items = items
    val next = pagingInfo?.nextOffset
    val media = items.mapNotNull { item -> item.data?.toMediaItem(cropCovers) }
    return SpotifySmartSearch.media(media, query, prioritize).map { it.toShelf() } to next
}

fun SearchDesktop.TracksV2?.toItemShelves(
    cropCovers: Boolean, query: String? = null, prioritize: Boolean = true,
): Pair<List<Shelf>, Long?> {
    if (this == null || items == null) return emptyList<Shelf>() to null
    val items = items
    val next = pagingInfo?.nextOffset
    val media = items.mapNotNull { item -> item.item?.data?.toTrack(cropCovers) }
    return SpotifySmartSearch.media(media, query, prioritize).map { it.toShelf() } to next
}

fun SearchDesktop.SearchItems?.toCategoryShelves(
    queries: Queries,
    cropCovers: Boolean,
): Pair<List<Shelf>, Long?> {
    if (this == null || items == null) return emptyList<Shelf>() to null
    val items = items
    val next = pagingInfo?.nextOffset
    return items.mapNotNull { item ->
        item.toGenreCategory(queries, cropCovers)
    } to next
}

private fun Wrapper.toGenreCategory(
    queries: Queries, cropCovers: Boolean,
): Shelf.Category? {
    val item = data
    if (item !is Item.Genre) return null
    val uri = item.uri ?: return null
    return Shelf.Category(
        id = uri,
        title = item.name ?: return null,
        feed = paged {
            val sections = queries.browsePage(uri, it).json.data.browse.sections
            val next = sections.pagingInfo?.nextOffset
            sections.toShelves(queries, cropCovers) to next
        }.toFeed()
    )
}

private fun SearchDesktop.SearchItems.toMediaShelf(id: String, title: String, cropCovers: Boolean, query: String) =
    items?.toMediaShelf(id, title, cropCovers, query)

private fun List<Wrapper>?.toMediaShelf(id: String, title: String, cropCovers: Boolean, query: String): Shelf? {
    if (this.isNullOrEmpty()) return null
    return Shelf.Lists.Items(
        id = id,
        title = title,
        list = SpotifySmartSearch.media(mapNotNull { it.toMediaItem(cropCovers) }, query)
    )
}

private fun List<SearchDesktop.TrackWrapperWrapper>?.toTrackShelf(
    id: String,
    title: String,
    cropCovers: Boolean,
    query: String,
): Shelf? {
    if (this.isNullOrEmpty()) return null
    return Shelf.Lists.Tracks(
        id = id,
        title = title,
        list = SpotifySmartSearch.media(mapNotNull { it.item?.data?.toTrack(cropCovers) }, query)
    )
}

fun Format.show(
    hasPremium: Boolean, supportsPlayPlay: Boolean, showWidevineStreams: Boolean,
) = when (this) {
    Format.FLAC_FLAC, Format.FLAC_FLAC_24BIT, Format.OGG_VORBIS_320 -> hasPremium && supportsPlayPlay
    Format.OGG_VORBIS_160 -> supportsPlayPlay
    Format.OGG_VORBIS_96 -> supportsPlayPlay
    Format.MP4_256 -> hasPremium && showWidevineStreams
    Format.MP4_128 -> showWidevineStreams
    else -> false
}

private fun BatchedExtensionResponse.extensionBytes(
    kind: ExtendedMetadataProto.ExtensionKind
): ByteArray? =
    extendedMetadataList
        .firstOrNull { it.extensionKind == kind }
        ?.extensionDataList
        ?.firstOrNull()
        ?.takeIf { it.hasExtensionData() }
        ?.extensionData?.value?.toByteArray()

private fun ByteArray.toHex(): String =
    joinToString("") { "%02x".format(it) }

fun BatchedExtensionResponse.toTrack(
    hasPremium: Boolean,
    supportsPlayPlay: Boolean,
    showWidevineStreams: Boolean,
): Track {

    val trackBytes = extensionBytes(ExtendedMetadataProto.ExtensionKind.TRACK_V4) ?: ByteArray(0)
    val trackProto = if (trackBytes.isNotEmpty())
        ExtendedMetadataProto.Track.parseFrom(trackBytes) else null

    val audioFilesBytes =
        extensionBytes(ExtendedMetadataProto.ExtensionKind.AUDIO_FILES) ?: ByteArray(0)
    val audioFiles = if (audioFilesBytes.isNotEmpty())
        AudioFilesExtensionResponse.parseFrom(audioFilesBytes) else null

    val gid = trackProto?.takeIf { it.hasGid() }?.gid?.toByteArray()
    val id = "spotify:track:${Base62.encode(gid?.toHex() ?: "")}"
    val title = trackProto?.name ?: ""

    val streamables = mutableListOf<Streamable>()
    audioFiles?.filesList?.forEach {
        it.takeIf { it.file.format.show(hasPremium, supportsPlayPlay, showWidevineStreams) }
            ?.let { audio ->
                val file = audio.file
                val formatName = file.format.name
                val formatNum = file.format.number
                val fileIdHex = file.fileId.toByteArray().toHex()
                streamables.add(
                    Streamable.server(
                        id = fileIdHex,
                        quality = AudioFormat.quality(formatNum),
                        title = formatName.replace("_", " "),
                        extras = mapOf(
                            "fileId" to fileIdHex,
                            "formatNum" to formatNum.toString(),
                            "formatName" to formatName,
                            "gid" to (gid?.toHex() ?: ""),
                        )
                    )
                )
            }
    }

    val alb = trackProto?.takeIf { it.hasAlbum() }?.album?.let { album ->
        if (!album.hasGid() || album.gid.size() != 16) return@let null
        val albumGid = album.gid.toByteArray()
        val albumId = Base62.encode(albumGid.toHex())
        Album(
            id = "spotify:album:$albumId",
            title = album.name.ifEmpty { return@let null },
            cover = album.takeIf { it.hasCoverGroup() }?.coverGroup?.imageList
                ?.lastOrNull()?.takeIf { it.hasFileId() }?.fileId?.toByteArray()?.let {
                    "https://i.scdn.co/image/${it.toHex()}".toImageHolder()
                },
            artists = AdvancedMetadata.mergeArtists(album.artistList.mapNotNull {
                if (!it.hasGid() || it.gid.size() != 16) return@mapNotNull null
                val artistGid = it.gid.toByteArray()
                val artistId = Base62.encode(artistGid.toHex())
                Artist("spotify:artist:$artistId", it.name.ifBlank { return@mapNotNull null })
            }, emptyList()),
            releaseDate = album.takeIf { it.hasDate() }?.date?.let { date ->
                AdvancedMetadata.releaseDate(
                    date.year.takeIf { date.hasYear() },
                    date.month.takeIf { date.hasMonth() },
                    date.day.takeIf { date.hasDay() },
                )
            },
            label = if (album.hasLabel()) album.label else null,
        )
    }

    val roleArtists = (trackProto?.artistWithRoleList ?: emptyList()).mapNotNull {
        if (!it.hasArtistGid() || it.artistGid.size() != 16) return@mapNotNull null
        val artistGid = it.artistGid.toByteArray()
        val artistId = Base62.encode(artistGid.toHex())
        val name = it.artistName.ifBlank { return@mapNotNull null }
        val roleName = it.role.name.takeIf { it != "ARTIST_ROLE_UNKNOWN" && it.startsWith("ARTIST_ROLE_") }
            ?.removePrefix("ARTIST_ROLE_")?.replace('_', ' ')?.lowercase(Locale.ROOT)
            ?.replaceFirstChar { c -> c.uppercase() }
        Artist("spotify:artist:$artistId", name, subtitle = roleName)
    }
    val plainArtists = trackProto?.artistList.orEmpty().mapNotNull {
        if (!it.hasGid() || it.gid.size() != 16) return@mapNotNull null
        val artistId = Base62.encode(it.gid.toByteArray().toHex())
        Artist("spotify:artist:$artistId", it.name.ifBlank { return@mapNotNull null })
    }
    val artists = AdvancedMetadata.mergeArtists(plainArtists, roleArtists)

    return Track(
        id = id,
        title = title,
        cover = alb?.cover,
        streamables = streamables,
        duration = AdvancedMetadata.positive(trackProto?.duration?.toLong()),
        artists = artists,
        album = alb,
        albumOrderNumber = AdvancedMetadata.positive(trackProto?.number?.toLong()),
        albumDiscNumber = AdvancedMetadata.positive(trackProto?.discNumber?.toLong()),
        isrc = AdvancedMetadata.selectIsrc(trackProto?.externalIdList.orEmpty().map { it.type to it.id }),
        releaseDate = alb?.releaseDate,
        description = trackProto?.takeIf { it.hasAlbum() && it.album.hasLabel() }?.album?.label,
        isExplicit = trackProto?.explicit ?: false,
    )
}

fun UserProfileView.toArtist(): Artist? {
    return Artist(
        id = uri ?: return null,
        name = name ?: return null,
        cover = imageUrl?.toImageHolder(),
        bio = Localization.publicPlaylistCount(totalPublicPlaylistsCount),
        extras = mapOf(
            "followers" to followersCount?.toString().orEmpty(),
        )
    )
}

fun UserProfileView.toShelf(): Shelf? {
    if (publicPlaylists.isNullOrEmpty()) return null
    val playlists = publicPlaylists.mapNotNull {
        val owner = it.ownerUri?.let { uri ->
            Artist(id = uri, name = it.ownerName!!)
        }
        Playlist(
            id = it.uri ?: return@mapNotNull null,
            title = it.name ?: return@mapNotNull null,
            false,
            cover = it.imageUrl?.toImageHolder(),
            authors = listOfNotNull(owner)
        )
    }
    return Shelf.Lists.Items("${uri}_public_playlists", Localization.text("Public Playlists"), playlists)
}

fun UserFollowers.toShelf(id: String, title: String): Shelf? {
    if (profiles.isNullOrEmpty()) return null
    val users = profiles.mapNotNull {
        Artist(
            id = it.uri ?: return@mapNotNull null,
            name = it.name ?: return@mapNotNull null,
            cover = it.imageUrl?.toImageHolder()
        )
    }
    return Shelf.Lists.Items(id, title, users)
}

fun pagedLibrary(
    queries: Queries, filter: String? = null, folderUri: String? = null, cropCovers: Boolean,
) = paged { offset ->
    val res = queries.libraryV3(offset, filter, folderUri)
    val library = res.json.data?.me?.libraryV3 ?: return@paged emptyList<Shelf>() to null
    val shelves = library.items.mapNotNull { it.toShelf(queries, cropCovers) }
    val page = library.pagingInfo
    val offsetVal = page?.offset ?: 0L
    val limitVal = page?.limit ?: 10L
    val next = offsetVal + limitVal
    val total = library.totalCount ?: 0L
    shelves to if (total > next) next else null
}

fun LibraryV3.Item.toShelf(queries: Queries, cropCovers: Boolean): Shelf? {
    return if (item?.typename == "LibraryFolderResponseWrapper") {
        val folder = item.data as? Item.Folder ?: return null
        val folderUri = folder.uri ?: return null
        Shelf.Category(
            folderUri, folder.name.orEmpty(),
            pagedLibrary(queries, null, folderUri, cropCovers).toFeed()
        )
    } else item?.data?.toMediaItem(cropCovers)?.toShelf()
}

fun editablePlaylists(
    queries: Queries,
    track: String?,
    folderUri: String? = null,
    cropCovers: Boolean,
): PagedData<Pair<Playlist, Boolean>> =
    paged { offset ->
        val res = queries.editablePlaylists(
            offset, folderUri, track ?: "spotify:track:3z5lNLYtGC6LmvrxSbCQgd"
        ).json.data.me.editablePlaylists ?: return@paged emptyList<Pair<Playlist, Boolean>>() to null
        val playlists = res.items.mapNotNull {
            when (val item = it.item.data) {
                is Item.PseudoPlaylist -> {
                    val curated = it.curates ?: return@mapNotNull null
                    val playlist = item.toPlaylist(cropCovers) ?: return@mapNotNull null
                    listOfNotNull(playlist to curated)
                }

                is Item.Playlist -> {
                    val curated = it.curates ?: return@mapNotNull null
                    val playlist = item.toPlaylist(cropCovers) ?: return@mapNotNull null
                    listOfNotNull(playlist to curated)
                }

                is Item.Folder -> {
                    val uri = item.uri ?: return@mapNotNull null
                    editablePlaylists(queries, track, uri, cropCovers).loadAll()
                }

                else -> null
            }
        }.flatten()
        val page = res.pagingInfo
        val offsetVal = page?.offset ?: 0L
        val limitVal = page?.limit ?: 50L
        val next = offsetVal + limitVal
        val total = res.totalCount ?: 0L
        playlists to if (total > next) next else null
    }
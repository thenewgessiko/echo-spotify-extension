package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.models.Item
import dev.brahmkshatriya.echo.extension.spotify.models.Sections
import java.util.Locale

/** Home-only presentation policy. Never rewrite Spotify IDs or infer type from media titles. */
class HomeContentFilter(
    private val hidePodcasts: Boolean = false,
    private val hideAudiobooks: Boolean = false,
    private val presentation: HomePresentation = HomePresentation(),
) {
    val active: Boolean get() = hidePodcasts || hideAudiobooks

    fun allows(item: Item?): Boolean = when (item) {
        is Item.Podcast, is Item.Episode -> !hidePodcasts
        is Item.Audiobook, is Item.Chapter -> !hideAudiobooks
        else -> true // Unknown or ambiguous types retain the existing converter behavior.
    }

    fun visibleItems(items: List<Sections.ItemsItem>?): List<Sections.ItemsItem>? =
        if (!active) items else items?.filter { allows(it.content.data) }

    /** Keep a section if later pages could contain music. Never change server offsets or counts. */
    fun hideSection(typename: String?, section: Sections.Items?, title: String? = null): Boolean {
        if (presentation.hideSection(typename, title)) return true
        if (!active || typename !in filterableSections) return false
        val items = section?.items.orEmpty()
        if (items.isEmpty() || items.any { allows(it.content.data) }) return false
        if (typename == "HomeGenericSectionData" || typename == "HomeSpotlightSectionData") {
            if ((section?.totalCount ?: 0L) > items.size.toLong()) return false
        }
        return true
    }

    /** Only classify explicit facet names, not opaque IDs or editorial section titles. */
    fun allowsChip(id: String?, label: String?, locale: Locale = Locale.getDefault()): Boolean {
        if (!active) return true
        fun normalized(value: String?) = value.orEmpty().trim().lowercase(Locale.ROOT)
        val key = normalized(id)
        val name = normalized(label)
        if (hidePodcasts && (key == "podcasts" || name in setOf("podcasts", "podcast", normalized(Localization.text("Podcasts", locale))))) return false
        if (hideAudiobooks && (key == "audiobooks" || name in setOf("audiobooks", "audiobook", normalized(Localization.text("Audiobooks", locale))))) return false
        return true
    }

    private companion object {
        val filterableSections = setOf("BrowseGenericSectionData", "HomeGenericSectionData", "HomeSpotlightSectionData", "HomeShortsSectionData")
    }
}

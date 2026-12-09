package dev.brahmkshatriya.echo.extension

/** Home-only controls. Defaults preserve the current Home. */
class HomePresentation(
    val showFriday: Boolean = true,
    val showRadar: Boolean = true,
    val showRecent: Boolean = true,
    val hideRecommended: Boolean = false,
) {
    fun hideSection(typename: String?, title: String?): Boolean {
        if (typename !in nativeSections) return false
        return (!showRecent && HomeCustomizationLabels.isRecent(title)) ||
            (hideRecommended && HomeCustomizationLabels.isRecommended(title))
    }

    /** Lazy factories: a disabled card must not trigger discovery or metadata I/O. */
    suspend fun <T : Any> weeklyCards(friday: () -> T, radar: suspend () -> T?): List<T> {
        val cards = mutableListOf<T>()
        if (showFriday) cards.add(friday())
        if (showRadar) radar()?.let { cards.add(it) }
        return cards
    }

    private companion object {
        val nativeSections = setOf("HomeGenericSectionData", "HomeSpotlightSectionData", "HomeShortsSectionData")
    }
}

package dev.brahmkshatriya.echo.extension

import org.junit.Assert.*
import org.junit.Test

class SpotifySmartSearchTest {
    private data class Result(val id: String, val title: String, val artists: List<String> = emptyList())
    private fun result(id: String, title: String, vararg artists: String) = Result("spotify:track:$id", title, artists.toList())
    private fun rank(query: String, items: List<Result>, prioritize: Boolean = true) =
        SpotifySmartSearch.rank(items, query, prioritize, Result::id, Result::title, Result::artists)

    @Test fun exactTitlesMoveAheadAndTiesStayStable() {
        val a = result("a", "Song (Live)")
        val b = result("b", "Song")
        val c = result("c", "Song")
        val d = result("d", "Other")
        assertEquals(listOf(b, c, a, d), rank("song", listOf(a, b, d, c)))
    }
    @Test fun combinedArtistAndTitleInEitherOrder() {
        val a = result("a", "Song", "Other Artist")
        val b = result("b", "Song", "The Artist")
        val c = result("c", "Song remix", "The Artist")
        val items = listOf(a, c, b)
        assertEquals(listOf(b, a, c), rank("The Artist - Song", items))
        assertEquals(listOf(b, a, c), rank("Song The Artist", items))
    }
    @Test fun collaborationAndUnicodeAreSupported() {
        val a = result("a", "Été", "Autre")
        val b = result("b", "Été", "Nayelina", "TheNewGessiko")
        assertEquals(listOf(b, a), rank("NAYELINA & TheNewGessiko – ÉTÉ", listOf(a, b)))
        val c = result("c", "夜")
        val d = result("d", "夜明け")
        assertEquals(listOf(c, d), rank("夜", listOf(d, c)))
    }
    @Test fun duplicatesUseOnlyTheExactSpotifyIdentity() {
        val a = result("a", "Song", "Artist")
        val b = result("b", "Song", "Artist")
        val duplicate = a.copy(title = "Alternate metadata")
        assertEquals(listOf(a, b), rank("Song", listOf(a, duplicate, b)))
        val unknown = Result("", "Song")
        assertEquals(listOf(unknown, unknown), rank("Song", listOf(unknown, unknown)))
    }
    @Test fun laterPagesKeepOriginalOrder() {
        val a = result("a", "Other")
        val b = result("b", "Song")
        assertEquals(listOf(a, b), rank("Song", listOf(a, b, a), false))
    }
    @Test fun noMatchPreservesProviderOrderAndBlankQueryIsUnchanged() {
        val a = result("a", "Other")
        val b = result("b", "Song")
        assertEquals(listOf(a, b), rank("unknown", listOf(a, b)))
        assertEquals(listOf(a, a, b), rank(" ", listOf(a, a, b)))
    }
    @Test fun explicitVersionNamesAreNotStripped() {
        val a = result("a", "Song", "Artist")
        val b = result("b", "Song (Remix)", "Artist")
        assertEquals(listOf(b, a), rank("Song Remix", listOf(a, b)))
    }
}

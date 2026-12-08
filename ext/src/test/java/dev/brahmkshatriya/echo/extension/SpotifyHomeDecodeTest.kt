package dev.brahmkshatriya.echo.extension

import dev.brahmkshatriya.echo.extension.spotify.Json
import dev.brahmkshatriya.echo.extension.spotify.models.HomeFeed
import dev.brahmkshatriya.echo.extension.spotify.models.HomeSection
import dev.brahmkshatriya.echo.extension.spotify.models.Item
import org.junit.Assert.*
import org.junit.Test

class SpotifyHomeDecodeTest {
    private val json = Json()

    @Test
    fun nativePromotionDoesNotBreakHome() {
        val response = """{"data":{"home":{"sectionContainer":{"sections":{"items":[
          {"uri":"spotify:section:promotion","data":{"__typename":"HomePromotionSectionData"},"sectionItems":{"items":[
            {"uri":"spotify:promotion:fixture","content":{"__typename":"PromotionResponseWrapper","data":{"__typename":"PromotionDefaultNative","target":{"uri":"spotify:album:fixture"},"titleTranslation":{"text":"Featured"},"bodyTranslation":{"text":"New album"},"actions":[],"mediaSlot":{}}}}
          ]}},
          {"uri":"spotify:section:albums","data":{"__typename":"HomeGenericSectionData"},"sectionItems":{"items":[
            {"uri":"spotify:album:fixture","content":{"__typename":"AlbumResponseWrapper","data":{"__typename":"Album","uri":"spotify:album:fixture","name":"Fixture album"}}}
          ]}}
        ]}}}}}"""
        val sections = json.decode<HomeFeed>(response).data!!.home!!.sectionContainer!!.sections.items!!
        val promotion = sections[0].sectionItems!!.items!!.single().content.data!!
        assertTrue(promotion is Item.PromotionDefaultNative)
        assertNull(promotion.toMediaItem(false))
        val album = sections[1].sectionItems!!.items!!.single().content.data as Item.Album
        assertEquals("Fixture album", album.name)
    }

    @Test
    fun unknownItemDoesNotBreakPaginatedSection() {
        val response = """{"data":{"homeSections":{"sections":[{"sectionItems":{"items":[
          {"uri":"spotify:fixture:unknown","content":{"data":{"__typename":"FutureFixtureType","payload":{"anything":true}}}},
          {"uri":"spotify:album:fixture","content":{"data":{"__typename":"Album","name":"Fixture album"}}}
        ]}}]}}}"""
        val items = json.decode<HomeSection>(response).data.homeSections.sections.single().sectionItems.items!!
        val unknown = items[0].content.data as Item.Unknown
        assertEquals("FutureFixtureType", unknown.typename)
        assertNull(unknown.toMediaItem(false))
        assertTrue(items[1].content.data is Item.Album)
    }

    @Test
    fun knownTypesKeepTheirSerializers() {
        val album = json.decode<Item.Wrapper>("""{"data":{"__typename":"Album","name":"A"}}""").data
        val artist = json.decode<Item.Wrapper>("""{"data":{"__typename":"Artist","uri":"spotify:artist:fixture"}}""").data
        val playlist = json.decode<Item.Wrapper>("""{"data":{"__typename":"Playlist","name":"P"}}""").data
        val track = json.decode<Item.Wrapper>("""{"data":{"__typename":"Track","name":"T"}}""").data
        assertTrue(album is Item.Album)
        assertTrue(artist is Item.Artist)
        assertTrue(playlist is Item.Playlist)
        assertTrue(track is Item.Track)
    }

    @Test
    fun futureSectionTypeRemainsDynamic() {
        val response = """{"data":{"home":{"sectionContainer":{"sections":{"items":[{"data":{"__typename":"FutureSectionFixture"}}]}}}}}"""
        val type = json.decode<HomeFeed>(response).data!!.home!!.sectionContainer!!.sections.items!!.single().data!!.typename
        assertEquals("FutureSectionFixture", type)
    }

    @Test(expected = Json.DecodeException::class)
    fun malformedKnownTypeIsNotSilentlySwallowed() {
        json.decode<Item.Wrapper>("""{"data":{"__typename":"Album","name":{"invalid":true}}}""")
    }
}

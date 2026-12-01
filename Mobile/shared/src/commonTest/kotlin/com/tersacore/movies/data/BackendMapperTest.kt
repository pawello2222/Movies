package com.tersacore.movies.data

import com.tersacore.movies.data.remote.backend.BackendDetailsDto
import com.tersacore.movies.data.remote.backend.BackendFavoriteDto
import com.tersacore.movies.data.remote.backend.BackendMapper
import com.tersacore.movies.data.remote.backend.BackendPageDto
import com.tersacore.movies.data.remote.remoteJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BackendMapperTest {
    @Test
    fun mapsPage() {
        val json = """
            {"page":2,"totalPages":9,"totalResults":180,"results":[
              {"id":3,"title":"Three","overview":"o","releaseDate":"2026-05-05","voteAverage":7.0,"voteCount":5,
               "posterUrl":"https://img/p.jpg","backdropUrl":null}
            ]}
        """.trimIndent()

        val page = BackendMapper.page(remoteJson.decodeFromString<BackendPageDto>(json))

        assertEquals(2, page.page)
        assertEquals(9, page.totalPages)
        assertEquals("https://img/p.jpg", page.movies.single().posterUrl)
    }

    @Test
    fun mapsDetailsAndKeepsOnlyYoutubeTrailers() {
        val youtube = """{"id":1,"title":"T","genres":["Drama"],"trailer":{"name":"Trailer","site":"YouTube","key":"k"}}"""
        val vimeo = """{"id":1,"title":"T","trailer":{"name":"Trailer","site":"Vimeo","key":"k"}}"""

        assertEquals("k", BackendMapper.details(remoteJson.decodeFromString<BackendDetailsDto>(youtube)).trailer?.youtubeKey)
        assertNull(BackendMapper.details(remoteJson.decodeFromString<BackendDetailsDto>(vimeo)).trailer)
    }

    @Test
    fun mapsFavoriteTimestamp() {
        val json = """{"movieId":5,"title":"Five","addedAt":"2026-01-02T03:04:05Z"}"""

        val favorite = BackendMapper.favorite(remoteJson.decodeFromString<BackendFavoriteDto>(json))

        assertEquals(1_767_323_045_000, favorite.addedAtEpochMillis)
    }

    @Test
    fun ignoresMalformedFavoriteTimestamp() {
        val json = """{"movieId":5,"title":"Five","addedAt":"yesterday"}"""

        assertNull(BackendMapper.favorite(remoteJson.decodeFromString<BackendFavoriteDto>(json)).addedAtEpochMillis)
    }
}

package com.tersacore.movies.data.remote

import com.tersacore.movies.data.remote.backend.BackendDetailsDto
import com.tersacore.movies.data.remote.backend.BackendFavoriteDto
import com.tersacore.movies.data.remote.backend.BackendMapper
import com.tersacore.movies.data.remote.backend.BackendPageDto
import com.tersacore.movies.data.remote.remoteJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
        val youtube = """{"id":1,"title":"T","trailer":{"name":"Trailer","site":"YouTube","key":"dQw4w9WgXcQ"}}"""
        val vimeo = """{"id":1,"title":"T","trailer":{"name":"Trailer","site":"Vimeo","key":"dQw4w9WgXcQ"}}"""

        assertEquals(
            "dQw4w9WgXcQ",
            BackendMapper.details(remoteJson.decodeFromString<BackendDetailsDto>(youtube)).trailer?.youtubeKey,
        )
        assertNull(BackendMapper.details(remoteJson.decodeFromString<BackendDetailsDto>(vimeo)).trailer)
    }

    @Test
    fun rejectsTrailerKeysThatCouldBreakTheEmbedUrl() {
        val json = """{"id":1,"title":"T","trailer":{"name":"x","site":"YouTube","key":"abc\"><script>"}}"""

        assertNull(BackendMapper.details(remoteJson.decodeFromString<BackendDetailsDto>(json)).trailer)
    }

    @Test
    fun mapsExtendedFavoriteFields() {
        val json = """{"movieId":5,"title":"Five","overview":"O","voteCount":12,"backdropUrl":"https://img/b.jpg"}"""

        val favorite = BackendMapper.favorite(remoteJson.decodeFromString<BackendFavoriteDto>(json))

        assertEquals("O", favorite.overview)
        assertEquals(12, favorite.voteCount)
        assertEquals("https://img/b.jpg", favorite.backdropUrl)
    }

    @Test
    fun mapsFavoriteTimestamp() {
        val json = """{"movieId":5,"title":"Five","addedAt":"2026-01-02T03:04:05Z"}"""

        val favorite = BackendMapper.favorite(remoteJson.decodeFromString<BackendFavoriteDto>(json))

        assertEquals(1_767_323_045_000, favorite.addedAtEpochMillis)
    }

    @Test
    fun mapsPendingSnapshotFlagDefaultingToComplete() {
        val pending = """{"movieId":5,"title":"","snapshotPending":true}"""
        val legacy = """{"movieId":5,"title":"Five"}"""

        assertTrue(BackendMapper.favorite(remoteJson.decodeFromString<BackendFavoriteDto>(pending)).snapshotPending)
        assertFalse(BackendMapper.favorite(remoteJson.decodeFromString<BackendFavoriteDto>(legacy)).snapshotPending)
    }

    @Test
    fun ignoresMalformedFavoriteTimestamp() {
        val json = """{"movieId":5,"title":"Five","addedAt":"yesterday"}"""

        assertNull(BackendMapper.favorite(remoteJson.decodeFromString<BackendFavoriteDto>(json)).addedAtEpochMillis)
    }
}

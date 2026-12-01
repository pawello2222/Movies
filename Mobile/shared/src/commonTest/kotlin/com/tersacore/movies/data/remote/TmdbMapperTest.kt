package com.tersacore.movies.data.remote

import com.tersacore.movies.data.remote.remoteJson
import com.tersacore.movies.data.remote.tmdb.TmdbDetailsDto
import com.tersacore.movies.data.remote.tmdb.TmdbMapper
import com.tersacore.movies.data.remote.tmdb.TmdbPageDto
import com.tersacore.movies.data.remote.tmdb.TmdbVideoDto
import com.tersacore.movies.domain.model.ReleaseDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TmdbMapperTest {
    @Test
    fun mapsPageAndBuildsImageUrls() {
        val json = """
            {"page":1,"total_pages":3,"total_results":60,"results":[
              {"id":7,"title":"Seven","overview":"o","release_date":"2026-02-01","vote_average":8.1,"vote_count":42,
               "poster_path":"/p.jpg","backdrop_path":"/b.jpg","adult":false}
            ]}
        """.trimIndent()

        val page = TmdbMapper.page(remoteJson.decodeFromString<TmdbPageDto>(json))

        assertEquals(3, page.totalPages)
        val movie = page.movies.single()
        assertEquals("Seven", movie.title)
        assertEquals(ReleaseDate(2026, 2, 1), movie.releaseDate)
        assertEquals("https://image.tmdb.org/t/p/w500/p.jpg", movie.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w1280/b.jpg", movie.backdropUrl)
    }

    @Test
    fun toleratesMissingAndNullFields() {
        val json = """{"page":1,"results":[{"id":1,"title":"T","release_date":"","poster_path":null}]}"""

        val movie = TmdbMapper.page(remoteJson.decodeFromString<TmdbPageDto>(json)).movies.single()

        assertNull(movie.releaseDate)
        assertNull(movie.posterUrl)
        assertEquals("", movie.overview)
        assertEquals(0.0, movie.voteAverage)
    }

    @Test
    fun capsTotalPagesAtTmdbLimit() {
        val json = """{"page":1,"total_pages":40000,"results":[]}"""

        assertEquals(500, TmdbMapper.page(remoteJson.decodeFromString<TmdbPageDto>(json)).totalPages)
    }

    @Test
    fun mapsDetailsWithGenresAndTrailer() {
        val json = """
            {"id":9,"title":"Nine","overview":"o","release_date":"2025-12-24","vote_average":6.5,"vote_count":10,
             "runtime":0,"tagline":"","genres":[{"id":1,"name":"Drama"},{"id":2,"name":"Crime"}],
             "videos":{"results":[{"key":"abcdef123","name":"Trailer","site":"YouTube","type":"Trailer","official":true}]}}
        """.trimIndent()

        val details = TmdbMapper.details(remoteJson.decodeFromString<TmdbDetailsDto>(json))

        assertEquals(listOf("Drama", "Crime"), details.genres)
        assertNull(details.runtimeMinutes, "zero runtime means unknown")
        assertNull(details.tagline, "blank tagline means none")
        assertEquals("abcdef123", details.trailer?.youtubeKey)
    }

    @Test
    fun picksOfficialTrailerThenAnyTrailerThenTeaser() {
        fun video(key: String, type: String, official: Boolean = false, site: String = "YouTube") =
            TmdbVideoDto(key = key, name = key, site = site, type = type, official = official)
        val teaser = video("teaser-key", "Teaser")
        val plain = video("plain-key", "Trailer")
        val official = video("official-key", "Trailer", official = true)

        assertEquals("official-key", TmdbMapper.bestTrailer(listOf(teaser, plain, official))?.youtubeKey)
        assertEquals("plain-key", TmdbMapper.bestTrailer(listOf(teaser, plain))?.youtubeKey)
        assertEquals("teaser-key", TmdbMapper.bestTrailer(listOf(video("clip-key", "Clip"), teaser))?.youtubeKey)
        assertNull(
            TmdbMapper.bestTrailer(listOf(video("vimeo-key", "Trailer", site = "Vimeo"), video("clip-key", "Clip"))),
        )
        assertNull(
            TmdbMapper.bestTrailer(listOf(video("bad key!", "Trailer", official = true))),
            "unsafe keys are skipped",
        )
    }
}

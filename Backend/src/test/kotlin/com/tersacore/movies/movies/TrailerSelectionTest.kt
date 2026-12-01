package com.tersacore.movies.movies

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class TrailerSelectionTest {

    @Test
    fun `prefers an official YouTube trailer`() {
        val videos = listOf(teaser, unofficialTrailer, vimeoTrailer, officialTrailer)

        assertThat(selectTrailer(videos)?.key).isEqualTo(officialTrailer.key)
    }

    @Test
    fun `falls back to any YouTube trailer`() {
        assertThat(selectTrailer(listOf(teaser, vimeoTrailer, unofficialTrailer))?.key).isEqualTo(unofficialTrailer.key)
    }

    @Test
    fun `falls back to a teaser`() {
        assertThat(selectTrailer(listOf(featurette, teaser))?.key).isEqualTo(teaser.key)
    }

    @Test
    fun `returns null when nothing playable exists`() {
        assertThat(selectTrailer(listOf(featurette, vimeoTrailer))).isNull()
        assertThat(selectTrailer(emptyList())).isNull()
    }

    private companion object {
        val officialTrailer = TmdbVideo(name = "Official Trailer", site = "YouTube", key = "official", type = "Trailer", official = true)
        val unofficialTrailer = TmdbVideo(name = "Fan Trailer", site = "YouTube", key = "fan", type = "Trailer")
        val vimeoTrailer = TmdbVideo(name = "Vimeo Trailer", site = "Vimeo", key = "vimeo", type = "Trailer", official = true)
        val teaser = TmdbVideo(name = "Teaser", site = "YouTube", key = "teaser", type = "Teaser", official = true)
        val featurette = TmdbVideo(name = "Behind the scenes", site = "YouTube", key = "bts", type = "Featurette")
    }
}

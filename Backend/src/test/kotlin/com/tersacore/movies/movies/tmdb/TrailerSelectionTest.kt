package com.tersacore.movies.movies.tmdb

import com.tersacore.movies.movies.Trailer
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
        assertThat(selectTrailer(listOf(teaser, vimeoTrailer, unofficialTrailer))?.key)
            .isEqualTo(unofficialTrailer.key)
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

    @Test
    fun `skips incomplete videos and names a nameless trailer after its type`() {
        val videos = listOf(
            TmdbVideo(),
            TmdbVideo(name = "No key", site = "YouTube", key = " ", type = "Trailer", official = true),
            TmdbVideo(name = "No type", site = "YouTube", key = "untyped", official = true),
            TmdbVideo(site = "youtube", key = "nameless", type = "Trailer"),
        )

        assertThat(selectTrailer(videos)).isEqualTo(Trailer(name = "Trailer", site = "YouTube", key = "nameless"))
    }

    private companion object {
        val officialTrailer = youTube("Official Trailer", "official", "Trailer", official = true)
        val unofficialTrailer = youTube("Fan Trailer", "fan", "Trailer")
        val vimeoTrailer =
            TmdbVideo(name = "Vimeo Trailer", site = "Vimeo", key = "vimeo", type = "Trailer", official = true)
        val teaser = youTube("Teaser", "teaser", "Teaser", official = true)
        val featurette = youTube("Behind the scenes", "bts", "Featurette")

        fun youTube(name: String, key: String, type: String, official: Boolean = false) =
            TmdbVideo(name = name, site = "YouTube", key = key, type = type, official = official)
    }
}

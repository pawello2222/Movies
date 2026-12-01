package com.tersacore.movies

import com.tersacore.movies.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import java.util.UUID

class FavoritesFlowTest : IntegrationTest() {

    @Test
    fun `add, reject the duplicate, list, remove and reject the second removal`() {
        val favorites = "/api/v1/users/${UUID.randomUUID()}/favorites"

        assertThat(addFavorite(favorites, 550))
            .hasStatus(HttpStatus.CREATED)
            .hasHeader("Location", "$favorites/550")
            .bodyJson()
            .extractingPath("$.title").isEqualTo("Fight Club")

        assertThat(addFavorite(favorites, 550))
            .hasStatus(HttpStatus.CONFLICT)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()
            .extractingPath("$.status").isEqualTo(409)

        assertThat(addFavorite(favorites, 680)).hasStatus(HttpStatus.CREATED)

        assertThat(mvc.get().uri(favorites))
            .hasStatusOk()
            .bodyJson()
            .extractingPath("$[*].movieId").asArray().containsExactly(680, 550)

        assertThat(mvc.delete().uri("$favorites/550")).hasStatus(HttpStatus.NO_CONTENT)

        assertThat(mvc.delete().uri("$favorites/550"))
            .hasStatus(HttpStatus.NOT_FOUND)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)

        assertThat(mvc.get().uri(favorites))
            .hasStatusOk()
            .bodyJson()
            .extractingPath("$[*].movieId").asArray().containsExactly(680)
    }

    @Test
    fun `adding a movie unknown to TMDB is a 404 and stores nothing`() {
        val favorites = "/api/v1/users/${UUID.randomUUID()}/favorites"

        assertThat(addFavorite(favorites, 999_999))
            .hasStatus(HttpStatus.NOT_FOUND)
            .bodyJson()
            .extractingPath("$.detail").isEqualTo("No movie exists with id 999999.")

        assertThat(mvc.get().uri(favorites)).hasStatusOk().bodyJson().isEqualTo("[]")
    }

    @Test
    fun `movie details are cached per movie and language`() {
        val requestsBefore = tmdb.requestCount("/3/movie/680")

        repeat(2) {
            assertThat(mvc.get().uri("/api/v1/movies/680?language=en-GB"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.trailer.url").isEqualTo("https://www.youtube.com/watch?v=trailer-680")
        }

        assertThat(tmdb.requestCount("/3/movie/680") - requestsBefore).isEqualTo(1)
    }

    private fun addFavorite(favorites: String, movieId: Int) =
        mvc.post().uri(favorites).contentType(MediaType.APPLICATION_JSON).content("""{"movieId":$movieId}""")
}

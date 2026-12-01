package com.tersacore.movies

import com.tersacore.movies.favorites.FavoriteSnapshotFiller
import com.tersacore.movies.support.IntegrationTest
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType

class FavoritesFlowTest : IntegrationTest() {

    @Autowired
    private lateinit var snapshotFiller: FavoriteSnapshotFiller

    @Test
    fun `add, read, reject the duplicate, list, remove and reject the second removal`() {
        val favorites = "/api/v1/users/${UUID.randomUUID()}/favorites"

        val added = addFavorite(favorites, 550).exchange()
        assertThat(added)
            .hasStatus(HttpStatus.CREATED)
            .hasHeader("Location", "http://localhost$favorites/550")
            .bodyJson()
            .extractingPath("$.title").isEqualTo("Fight Club")
        assertThat(added).bodyJson().extractingPath("$.snapshotPending").isEqualTo(false)

        val location = checkNotNull(added.response.getHeader("Location"))
        val favorite = assertThat(mvc.get().uri(location)).hasStatusOk().bodyJson()
        favorite.extractingPath("$.movieId").isEqualTo(550)
        favorite.extractingPath("$.overview").isEqualTo("Overview of Fight Club")
        favorite.extractingPath("$.voteCount").isEqualTo(100)
        favorite.extractingPath("$.backdropUrl").isEqualTo("https://image.tmdb.org/t/p/w1280/backdrop-550.jpg")

        assertThat(addFavorite(favorites, 680)).hasStatus(HttpStatus.CREATED)

        assertThat(addFavorite(favorites, 550))
            .hasStatus(HttpStatus.CONFLICT)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()
            .extractingPath("$.status").isEqualTo(409)

        assertThat(mvc.get().uri(favorites))
            .hasStatusOk()
            .bodyJson()
            .extractingPath("$[*].movieId").asArray().containsExactly(680, 550)

        assertThat(mvc.delete().uri("$favorites/550")).hasStatus(HttpStatus.NO_CONTENT)

        assertThat(mvc.delete().uri("$favorites/550"))
            .hasStatus(HttpStatus.NOT_FOUND)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)

        assertThat(mvc.get().uri("$favorites/550"))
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
    fun `favorites keep working while TMDB is down and get their snapshot once it is back`() {
        val favorites = "/api/v1/users/${UUID.randomUUID()}/favorites"

        try {
            tmdb.failWith(503)
            val added = assertThat(addFavorite(favorites, 13))
                .hasStatus(HttpStatus.CREATED)
                .hasHeader("Location", "http://localhost$favorites/13")
                .bodyJson()
            added.extractingPath("$.snapshotPending").isEqualTo(true)
            added.extractingPath("$.title").isEqualTo("")
            // TMDB doesn't know this id, but while it is down that can't be told yet.
            assertThat(addFavorite(favorites, 777_777)).hasStatus(HttpStatus.CREATED)
            assertThat(addFavorite(favorites, 13)).hasStatus(HttpStatus.CONFLICT)

            val listed = assertThat(mvc.get().uri(favorites)).hasStatusOk().bodyJson()
            listed.extractingPath("$[*].movieId").asArray().containsExactly(777_777, 13)
            listed.extractingPath("$[*].snapshotPending").asArray().containsExactly(true, true)
            listed.extractingPath("$[1].voteCount").isEqualTo(0)
            listed.extractingPath("$[1].posterUrl").isNull()

            assertThat(snapshotFiller.fillPendingSnapshots().failed).isEqualTo(2)
            assertThat(mvc.get().uri("$favorites/13")).hasStatusOk().bodyJson()
                .extractingPath("$.snapshotPending").isEqualTo(true)
        } finally {
            tmdb.failWith(null)
        }

        assertThat(snapshotFiller.fillPendingSnapshots().catalogUnavailable).isFalse()

        val listed = assertThat(mvc.get().uri(favorites)).hasStatusOk().bodyJson()
        listed.extractingPath("$[*].movieId").asArray().containsExactly(13)
        listed.extractingPath("$[0].snapshotPending").isEqualTo(false)
        listed.extractingPath("$[0].title").isEqualTo("Forrest Gump")
        listed.extractingPath("$[0].overview").isEqualTo("Overview of Forrest Gump")
        listed.extractingPath("$[0].voteCount").isEqualTo(100)
        listed.extractingPath("$[0].posterUrl").isEqualTo("https://image.tmdb.org/t/p/w500/poster-13.jpg")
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

    @Test
    fun `movie lists are cached per category, page and language, whatever the language's case`() {
        val requestsBefore = tmdb.requestCount("/3/movie/upcoming")

        listOf("de-AT", "DE-at", "de-at").forEach { language ->
            assertThat(mvc.get().uri("/api/v1/movies?category=upcoming&page=3&language=$language"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.results[*].id").asArray().containsExactlyInAnyOrder(550, 680, 13)
        }

        assertThat(tmdb.requestCount("/3/movie/upcoming") - requestsBefore).isEqualTo(1)
    }

    @Test
    fun `unknown movie ids are cached briefly in every language`() {
        val requestsBefore = tmdb.requestCount("/3/movie/424242")

        listOf("en-US", "fr-FR", "en-US").forEach { language ->
            assertThat(mvc.get().uri("/api/v1/movies/424242?language=$language")).hasStatus(HttpStatus.NOT_FOUND)
        }

        assertThat(tmdb.requestCount("/3/movie/424242") - requestsBefore).isEqualTo(1)
    }

    @Test
    fun `failures are not cached, so the next request asks TMDB again`() {
        val path = "/api/v1/movies?category=top_rated&page=7&language=it-IT"
        val requestsBefore = tmdb.requestCount("/3/movie/top_rated")

        try {
            tmdb.failWith(500)
            assertThat(mvc.get().uri(path)).hasStatus(HttpStatus.BAD_GATEWAY)
        } finally {
            tmdb.failWith(null)
        }
        assertThat(mvc.get().uri(path)).hasStatusOk()
        assertThat(mvc.get().uri(path)).hasStatusOk()

        assertThat(tmdb.requestCount("/3/movie/top_rated") - requestsBefore).isEqualTo(2)
    }

    private fun addFavorite(favorites: String, movieId: Int) =
        mvc.post().uri(favorites).contentType(MediaType.APPLICATION_JSON).content("""{"movieId":$movieId}""")
}

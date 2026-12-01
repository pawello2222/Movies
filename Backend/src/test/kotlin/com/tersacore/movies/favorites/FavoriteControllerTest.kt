package com.tersacore.movies.favorites

import com.tersacore.movies.common.ImageUrlResolver
import com.tersacore.movies.common.TmdbProperties
import com.tersacore.movies.movies.MovieNotFoundException
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.BDDMockito.willThrow
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.assertj.MockMvcTester
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@WebMvcTest(FavoriteController::class)
@Import(ImageUrlResolver::class)
@EnableConfigurationProperties(TmdbProperties::class)
class FavoriteControllerTest(@Autowired private val mvc: MockMvcTester) {

    @MockitoBean
    private lateinit var favoriteService: FavoriteService

    private val userId = UUID.fromString("3f0c2a8e-6a4e-4f7b-9a59-0c1d2e3f4a5b")
    private val favorites = "/api/v1/users/$userId/favorites"

    @Test
    fun `lists favorites in service order`() {
        given(favoriteService.favorites(userId)).willReturn(
            listOf(favorite(680, Instant.parse("2026-12-02T00:00:00Z")), favorite(550).copy(posterPath = null)),
        )

        val result = assertThat(mvc.get().uri(favorites)).hasStatusOk().bodyJson()

        result.extractingPath("$[*].movieId").asArray().containsExactly(680, 550)
        result.extractingPath("$[0].posterUrl").isEqualTo("https://image.tmdb.org/t/p/w500/poster-680.jpg")
        result.extractingPath("$[0].addedAt").isEqualTo("2026-12-02T00:00:00Z")
        result.extractingPath("$[1].posterUrl").isNull()
    }

    @Test
    fun `rejects a user id that is not a UUID`() {
        val result = assertThat(mvc.get().uri("/api/v1/users/not-a-uuid/favorites"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()

        result.extractingPath("$.errors[0].field").isEqualTo("userId")
        result.extractingPath("$.errors[0].message").isEqualTo("must be a valid UUID")
        verifyNoInteractions(favoriteService)
    }

    @Test
    fun `adds a favorite and points to it`() {
        given(favoriteService.add(userId, 550)).willReturn(favorite(550))

        val result = assertThat(add("""{"movieId":550}"""))
            .hasStatus(HttpStatus.CREATED)
            .hasHeader("Location", "$favorites/550")
            .bodyJson()

        result.extractingPath("$.movieId").isEqualTo(550)
        result.extractingPath("$.title").isEqualTo("Movie 550")
        result.extractingPath("$.releaseDate").isEqualTo("1999-10-15")
        result.extractingPath("$.voteAverage").isEqualTo(8.4)
    }

    @ParameterizedTest
    @ValueSource(strings = ["{}", """{"movieId":null}"""])
    fun `rejects a missing movie id`(body: String) {
        val result = assertThat(add(body))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()

        result.extractingPath("$.instance").isEqualTo(favorites)
        result.extractingPath("$.errors[0].field").isEqualTo("movieId")
        result.extractingPath("$.errors[0].message").isEqualTo("must be an integer")
        verifyNoInteractions(favoriteService)
    }

    @ParameterizedTest
    @ValueSource(ints = [0, -3])
    fun `rejects a non-positive movie id`(movieId: Int) {
        val result = assertThat(add("""{"movieId":$movieId}"""))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()

        result.extractingPath("$.errors[0].field").isEqualTo("movieId")
        result.extractingPath("$.errors[0].message").isEqualTo("must be greater than 0")
        verifyNoInteractions(favoriteService)
    }

    @Test
    fun `rejects a movie id that is not a number`() {
        val result = assertThat(add("""{"movieId":"abc"}""")).hasStatus(HttpStatus.BAD_REQUEST).bodyJson()

        result.extractingPath("$.errors[0].field").isEqualTo("movieId")
        result.extractingPath("$.errors[0].message").isEqualTo("must be an integer")
    }

    @Test
    fun `rejects a body that is not JSON`() {
        assertThat(add("movieId=550"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()
            .extractingPath("$.detail").isEqualTo("The request body is missing or malformed.")
    }

    @Test
    fun `answers 409 when the movie is already a favorite`() {
        given(favoriteService.add(userId, 550)).willThrow(FavoriteAlreadyExistsException(userId, 550))

        assertThat(add("""{"movieId":550}"""))
            .hasStatus(HttpStatus.CONFLICT)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()
            .extractingPath("$.detail").isEqualTo("Movie 550 is already a favorite of user $userId.")
    }

    @Test
    fun `answers 404 when TMDB doesn't know the movie`() {
        given(favoriteService.add(userId, 999)).willThrow(MovieNotFoundException(999))

        assertThat(add("""{"movieId":999}""")).hasStatus(HttpStatus.NOT_FOUND)
    }

    @Test
    fun `removes a favorite`() {
        assertThat(mvc.delete().uri("$favorites/550")).hasStatus(HttpStatus.NO_CONTENT)

        then(favoriteService).should().remove(userId, 550)
    }

    @Test
    fun `answers 404 when removing a movie that isn't a favorite`() {
        willThrow(FavoriteNotFoundException(userId, 550)).given(favoriteService).remove(userId, 550)

        assertThat(mvc.delete().uri("$favorites/550"))
            .hasStatus(HttpStatus.NOT_FOUND)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()
            .extractingPath("$.detail").isEqualTo("Movie 550 is not a favorite of user $userId.")
    }

    @Test
    fun `rejects removing a non-positive movie id`() {
        assertThat(mvc.delete().uri("$favorites/0"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson()
            .extractingPath("$.errors[0].field").isEqualTo("movieId")
    }

    private fun add(body: String) = mvc.post().uri(favorites).contentType(MediaType.APPLICATION_JSON).content(body)

    private fun favorite(movieId: Int, createdAt: Instant = Instant.parse("2026-12-01T00:00:00Z")) =
        Favorite(
            id = FavoriteId(userId, movieId),
            title = "Movie $movieId",
            posterPath = "/poster-$movieId.jpg",
            releaseDate = LocalDate.of(1999, 10, 15),
            voteAverage = 8.4,
            createdAt = createdAt,
        )
}

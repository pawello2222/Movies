package com.tersacore.movies.movies

import com.tersacore.movies.movies.tmdb.ImageUrlResolver
import com.tersacore.movies.movies.tmdb.TmdbProperties
import com.tersacore.movies.movies.tmdb.TmdbRateLimitedException
import com.tersacore.movies.movies.tmdb.TmdbTimeoutException
import com.tersacore.movies.movies.tmdb.TmdbUnavailableException
import java.time.LocalDate
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.BDDMockito.given
import org.mockito.BDDMockito.then
import org.mockito.Mockito.verifyNoInteractions
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.assertj.MockMvcTester

@WebMvcTest(MovieController::class)
@Import(MovieDtoMapper::class, ImageUrlResolver::class)
@EnableConfigurationProperties(TmdbProperties::class)
class MovieControllerTest(@Autowired private val mvc: MockMvcTester) {

    @MockitoBean
    private lateinit var movieService: MovieService

    @Test
    fun `lists a category with absolute image URLs`() {
        given(movieService.moviePage(MovieCategory.NOW_PLAYING, 2, Language.DEFAULT)).willReturn(page)

        val result = assertThat(mvc.get().uri("/api/v1/movies?category=now_playing&page=2"))
            .hasStatusOk()
            .hasContentType(MediaType.APPLICATION_JSON)
            .bodyJson()

        result.extractingPath("$.page").isEqualTo(2)
        result.extractingPath("$.totalPages").isEqualTo(42)
        result.extractingPath("$.totalResults").isEqualTo(836)
        result.extractingPath("$.results[0].id").isEqualTo(550)
        result.extractingPath("$.results[0].releaseDate").isEqualTo("1999-10-15")
        result.extractingPath("$.results[0].posterUrl").isEqualTo("https://image.tmdb.org/t/p/w500/poster.jpg")
        result.extractingPath("$.results[0].backdropUrl").isNull()
    }

    @Test
    fun `binds the category case-insensitively and passes the language through`() {
        given(movieService.moviePage(MovieCategory.TOP_RATED, 1, Language.of("pl-PL"))).willReturn(page)

        assertThat(mvc.get().uri("/api/v1/movies?category=TOP_RATED&language=pl-PL")).hasStatusOk()

        then(movieService).should().moviePage(MovieCategory.TOP_RATED, 1, Language.of("pl-PL"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["EN-us", "en-us", "En-US"])
    fun `normalises the language, so equivalent tags share a cache entry`(language: String) {
        given(movieService.moviePage(MovieCategory.UPCOMING, 1, Language.DEFAULT)).willReturn(page)

        assertThat(mvc.get().uri("/api/v1/movies?category=upcoming&language=$language")).hasStatusOk()

        then(movieService).should().moviePage(MovieCategory.UPCOMING, 1, Language.DEFAULT)
    }

    @Test
    fun `rejects an unknown category with a problem listing the allowed values`() {
        val result = assertThat(mvc.get().uri("/api/v1/movies?category=popular"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()

        result.doesNotHavePath("$.type")
        result.extractingPath("$.title").isEqualTo("Bad Request")
        result.extractingPath("$.status").isEqualTo(400)
        result.extractingPath("$.instance").isEqualTo("/api/v1/movies")
        result.extractingPath("$.errors[0].field").isEqualTo("category")
        result.extractingPath("$.errors[0].message").isEqualTo("must be one of: now_playing, upcoming, top_rated")
    }

    @Test
    fun `requires a category`() {
        assertThat(mvc.get().uri("/api/v1/movies"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson()
            .extractingPath("$.errors[0].field").isEqualTo("category")
    }

    @ParameterizedTest
    @ValueSource(strings = ["0", "501", "-1"])
    fun `rejects a page outside 1 to 500`(page: String) {
        assertThat(mvc.get().uri("/api/v1/movies?category=upcoming&page=$page"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson()
            .extractingPath("$.errors[0].field").isEqualTo("page")
    }

    @ParameterizedTest
    @ValueSource(strings = ["english", "xx", "en-XX", "en-US-x-private", "en_US"])
    fun `rejects a malformed or unknown language without calling TMDB`(language: String) {
        val result = assertThat(mvc.get().uri("/api/v1/movies?category=upcoming&language=$language"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson()

        result.extractingPath("$.errors[0].field").isEqualTo("language")
        result.extractingPath("$.errors[0].message").isEqualTo(LANGUAGE_MESSAGE)
        verifyNoInteractions(movieService)
    }

    @Test
    fun `returns details with the trailer URL`() {
        given(movieService.movieDetails(550, Language.DEFAULT)).willReturn(details)

        val result = assertThat(mvc.get().uri("/api/v1/movies/550")).hasStatusOk().bodyJson()

        result.extractingPath("$.id").isEqualTo(550)
        result.extractingPath("$.runtime").isEqualTo(139)
        result.extractingPath("$.genres").asArray().containsExactly("Drama")
        result.extractingPath("$.tagline").isNull()
        result.extractingPath("$.backdropUrl").isEqualTo("https://image.tmdb.org/t/p/w1280/backdrop.jpg")
        result.extractingPath("$.trailer.key").isEqualTo("abc123")
        result.extractingPath("$.trailer.site").isEqualTo("YouTube")
        result.extractingPath("$.trailer.url").isEqualTo("https://www.youtube.com/watch?v=abc123")
    }

    @Test
    fun `returns a null trailer when the movie has none`() {
        given(movieService.movieDetails(550, Language.DEFAULT)).willReturn(details.copy(trailer = null))

        assertThat(mvc.get().uri("/api/v1/movies/550")).hasStatusOk().bodyJson().extractingPath("$.trailer").isNull()
    }

    @Test
    fun `maps an unknown movie to 404`() {
        given(movieService.movieDetails(999, Language.DEFAULT)).willThrow(MovieNotFoundException(999))

        val result = assertThat(mvc.get().uri("/api/v1/movies/999"))
            .hasStatus(HttpStatus.NOT_FOUND)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()

        result.extractingPath("$.detail").isEqualTo("No movie exists with id 999.")
        result.extractingPath("$.instance").isEqualTo("/api/v1/movies/999")
    }

    @ParameterizedTest
    @ValueSource(strings = ["0", "-5", "abc"])
    fun `rejects an invalid movie id`(movieId: String) {
        assertThat(mvc.get().uri("/api/v1/movies/$movieId"))
            .hasStatus(HttpStatus.BAD_REQUEST)
            .bodyJson()
            .extractingPath("$.errors[0].field").isEqualTo("movieId")
    }

    @Test
    fun `maps TMDB failures to 502`() {
        given(movieService.movieDetails(550, Language.DEFAULT)).willThrow(TmdbUnavailableException())

        assertThat(mvc.get().uri("/api/v1/movies/550"))
            .hasStatus(HttpStatus.BAD_GATEWAY)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()
            .extractingPath("$.status").isEqualTo(502)
    }

    @Test
    fun `maps TMDB rate limiting to 503 and passes Retry-After on`() {
        given(movieService.movieDetails(550, Language.DEFAULT)).willThrow(TmdbRateLimitedException("12"))

        assertThat(mvc.get().uri("/api/v1/movies/550"))
            .hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
            .hasHeader("Retry-After", "12")
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .bodyJson()
            .extractingPath("$.status").isEqualTo(503)
    }

    @Test
    fun `omits Retry-After on 503 when TMDB sent none`() {
        given(movieService.movieDetails(550, Language.DEFAULT)).willThrow(TmdbRateLimitedException(null))

        assertThat(mvc.get().uri("/api/v1/movies/550"))
            .hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
            .doesNotContainHeader("Retry-After")
    }

    @Test
    fun `answers an unsupported method with a 405 problem`() {
        assertThat(mvc.put().uri("/api/v1/movies/550"))
            .hasStatus(HttpStatus.METHOD_NOT_ALLOWED)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
            .containsHeader("Allow")
    }

    @Test
    fun `answers an unacceptable Accept header with 406`() {
        given(movieService.movieDetails(550, Language.DEFAULT)).willReturn(details)

        assertThat(mvc.get().uri("/api/v1/movies/550").accept(MediaType.TEXT_HTML))
            .hasStatus(HttpStatus.NOT_ACCEPTABLE)
            .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
    }

    @Test
    fun `maps TMDB timeouts to 504`() {
        given(movieService.moviePage(MovieCategory.UPCOMING, 1, Language.DEFAULT))
            .willThrow(TmdbTimeoutException(RuntimeException("timed out")))

        assertThat(mvc.get().uri("/api/v1/movies?category=upcoming"))
            .hasStatus(HttpStatus.GATEWAY_TIMEOUT)
            .bodyJson()
            .extractingPath("$.status").isEqualTo(504)
    }

    private companion object {
        val summary = MovieSummary(
            id = 550,
            title = "Fight Club",
            overview = "An insomniac and a soap salesman.",
            releaseDate = LocalDate.of(1999, 10, 15),
            voteAverage = 8.4,
            voteCount = 30126,
            posterPath = "/poster.jpg",
            backdropPath = null,
        )
        val page = MoviePage(page = 2, totalPages = 42, totalResults = 836, results = listOf(summary))
        val details = MovieDetails(
            summary = summary.copy(backdropPath = "/backdrop.jpg"),
            runtime = 139,
            genres = listOf("Drama"),
            tagline = null,
            trailer = Trailer(name = "Official Trailer", site = "YouTube", key = "abc123"),
        )
    }
}

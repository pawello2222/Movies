package com.tersacore.movies.movies

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatExceptionOfType
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withException
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.net.SocketTimeoutException
import java.net.URI
import java.time.LocalDate

class TmdbClientTest {

    private val builder = RestClient.builder().baseUrl(BASE_URL)
    private val server = MockRestServiceServer.bindTo(builder).build()
    private val client = TmdbClient(builder.build())

    @AfterEach
    fun verifyRequests() = server.verify()

    @Test
    fun `maps a movie page`() {
        server.expect(requestTo("$BASE_URL/movie/now_playing?page=2&language=en-US"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess(PAGE_JSON, MediaType.APPLICATION_JSON))

        val page = client.moviePage(MovieCategory.NOW_PLAYING, 2, "en-US")

        assertThat(page.page).isEqualTo(2)
        assertThat(page.totalPages).isEqualTo(MAX_PAGE)
        assertThat(page.totalResults).isEqualTo(20_000)
        assertThat(page.results).containsExactly(
            MovieSummary(
                id = 550,
                title = "Fight Club",
                overview = "An insomniac and a soap salesman.",
                releaseDate = LocalDate.of(1999, 10, 15),
                voteAverage = 8.4,
                voteCount = 30126,
                posterPath = "/poster.jpg",
                backdropPath = "/backdrop.jpg",
            ),
            MovieSummary(
                id = 1,
                title = "Untitled",
                overview = "",
                releaseDate = null,
                voteAverage = 0.0,
                voteCount = 0,
                posterPath = null,
                backdropPath = null,
            ),
        )
    }

    @Test
    fun `maps details with the best trailer`() {
        server.expect(requestTo(URI.create("$BASE_URL/movie/550?language=pl-PL&append_to_response=videos&include_video_language=pl%2Cen%2Cnull")))
            .andExpect(queryParam("append_to_response", "videos"))
            .andRespond(withSuccess(DETAILS_JSON, MediaType.APPLICATION_JSON))

        val details = client.movieDetails(550, "pl-PL")

        assertThat(details.summary.title).isEqualTo("Fight Club")
        assertThat(details.runtime).isEqualTo(139)
        assertThat(details.genres).containsExactly("Drama", "Thriller")
        assertThat(details.tagline).isNull()
        assertThat(details.trailer).isEqualTo(Trailer(name = "Official Trailer", site = "YouTube", key = "official"))
    }

    @Test
    fun `maps 404 to MovieNotFoundException`() {
        server.expect(requestTo(URI.create("$BASE_URL/movie/999?language=en-US&append_to_response=videos&include_video_language=en%2Cnull")))
            .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON).body(NOT_FOUND_JSON))

        assertThatExceptionOfType(MovieNotFoundException::class.java)
            .isThrownBy { client.movieDetails(999, "en-US") }
            .satisfies({ assertThat(it.statusCode).isEqualTo(HttpStatus.NOT_FOUND) })
    }

    @ParameterizedTest
    @ValueSource(ints = [401, 429, 500, 503])
    fun `maps other error statuses to TmdbUnavailableException`(status: Int) {
        server.expect(requestTo("$BASE_URL/movie/upcoming?page=1&language=en-US"))
            .andRespond(withStatus(HttpStatus.valueOf(status)))

        assertThatExceptionOfType(TmdbUnavailableException::class.java)
            .isThrownBy { client.moviePage(MovieCategory.UPCOMING, 1, "en-US") }
            .satisfies({ assertThat(it.statusCode).isEqualTo(HttpStatus.BAD_GATEWAY) })
    }

    @Test
    fun `maps a 5xx on details to TmdbUnavailableException rather than 404`() {
        server.expect(requestTo(URI.create("$BASE_URL/movie/550?language=en-US&append_to_response=videos&include_video_language=en%2Cnull")))
            .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR))

        assertThatExceptionOfType(TmdbUnavailableException::class.java).isThrownBy { client.movieDetails(550, "en-US") }
    }

    @Test
    fun `maps a timeout to TmdbTimeoutException`() {
        server.expect(requestTo("$BASE_URL/movie/top_rated?page=1&language=en-US"))
            .andRespond(withException(SocketTimeoutException("Read timed out")))

        assertThatExceptionOfType(TmdbTimeoutException::class.java)
            .isThrownBy { client.moviePage(MovieCategory.TOP_RATED, 1, "en-US") }
            .satisfies({ assertThat(it.statusCode).isEqualTo(HttpStatus.GATEWAY_TIMEOUT) })
    }

    @Test
    fun `maps an unreadable body to TmdbUnavailableException`() {
        server.expect(requestTo("$BASE_URL/movie/top_rated?page=1&language=en-US"))
            .andRespond(withSuccess("""{"page":"not a number"""", MediaType.APPLICATION_JSON))

        assertThatExceptionOfType(TmdbUnavailableException::class.java)
            .isThrownBy { client.moviePage(MovieCategory.TOP_RATED, 1, "en-US") }
    }

    private companion object {
        const val BASE_URL = "https://tmdb.test/3"

        const val PAGE_JSON = """
            {
              "page": 2,
              "total_pages": 1000,
              "total_results": 20000,
              "results": [
                {
                  "id": 550,
                  "title": "Fight Club",
                  "overview": "An insomniac and a soap salesman.",
                  "release_date": "1999-10-15",
                  "vote_average": 8.4,
                  "vote_count": 30126,
                  "poster_path": "/poster.jpg",
                  "backdrop_path": "/backdrop.jpg",
                  "adult": false,
                  "genre_ids": [18]
                },
                { "id": 1, "title": "Untitled", "overview": "", "release_date": "", "poster_path": null }
              ]
            }
        """

        const val DETAILS_JSON = """
            {
              "id": 550,
              "title": "Fight Club",
              "overview": "An insomniac and a soap salesman.",
              "release_date": "1999-10-15",
              "vote_average": 8.4,
              "vote_count": 30126,
              "poster_path": "/poster.jpg",
              "backdrop_path": "/backdrop.jpg",
              "runtime": 139,
              "genres": [{ "id": 18, "name": "Drama" }, { "id": 53, "name": "Thriller" }],
              "tagline": "",
              "videos": {
                "results": [
                  { "name": "Teaser", "site": "YouTube", "key": "teaser", "type": "Teaser", "official": true },
                  { "name": "Fan Trailer", "site": "YouTube", "key": "fan", "type": "Trailer", "official": false },
                  { "name": "Official Trailer", "site": "YouTube", "key": "official", "type": "Trailer", "official": true }
                ]
              }
            }
        """

        const val NOT_FOUND_JSON = """{"success":false,"status_code":34,"status_message":"Not found."}"""
    }
}

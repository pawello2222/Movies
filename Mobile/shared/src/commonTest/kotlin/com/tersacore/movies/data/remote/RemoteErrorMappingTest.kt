package com.tersacore.movies.data.remote

import com.tersacore.movies.data.remote.backend.BackendFavoritesRemoteDataSource
import com.tersacore.movies.data.remote.backend.BackendMovieRemoteDataSource
import com.tersacore.movies.data.remote.createHttpClient
import com.tersacore.movies.data.remote.tmdb.TmdbMovieRemoteDataSource
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.MovieCategory
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

class RemoteErrorMappingTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<HttpRequestData>()

    private fun engine(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        MockEngine { request ->
            requests += request
            handler(request)
        }

    private fun tmdb(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        TmdbMovieRemoteDataSource(createHttpClient(engine(handler)), accessToken = "token", language = "en-US")

    private suspend fun assertError(expected: DataError, block: suspend () -> Unit) {
        assertEquals(expected, assertFailsWith<DataException> { block() }.error)
    }

    @Test
    fun tmdbBuildsAuthenticatedCategoryRequest() = runTest {
        val source = tmdb { respond("""{"page":2,"total_pages":5,"results":[]}""", headers = jsonHeaders) }

        val page = source.moviePage(MovieCategory.TOP_RATED, page = 2)

        val request = requests.single()
        assertEquals("/3/movie/top_rated", request.url.encodedPath)
        assertEquals("2", request.url.parameters["page"])
        assertEquals("en-US", request.url.parameters["language"])
        assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
        assertEquals(5, page.totalPages)
    }

    @Test
    fun tmdbRequestsVideosWithDetails() = runTest {
        val source = tmdb { respond("""{"id":4,"title":"Four"}""", headers = jsonHeaders) }

        source.movieDetails(4)

        assertEquals("/3/movie/4", requests.single().url.encodedPath)
        assertEquals("videos", requests.single().url.parameters["append_to_response"])
    }

    @Test
    fun mapsHttpStatusesToDataErrors() = runTest {
        val cases = mapOf(
            HttpStatusCode.Unauthorized to DataError.Unauthorized,
            HttpStatusCode.NotFound to DataError.NotFound,
            HttpStatusCode.BadRequest to DataError.Client(400),
            HttpStatusCode.ServiceUnavailable to DataError.Server(503),
        )
        cases.forEach { (status, expected) ->
            val source = tmdb { respond("{}", status, jsonHeaders) }
            assertError(expected) { source.movieDetails(1) }
        }
    }

    @Test
    fun mapsMalformedBodyToSerializationError() = runTest {
        val source = tmdb { respond("""{"unexpected":true}""", headers = jsonHeaders) }

        assertError(DataError.Serialization) { source.moviePage(MovieCategory.UPCOMING, 1) }
    }

    @Test
    fun mapsNonJsonBodyToSerializationError() = runTest {
        val source = tmdb { respond("<html></html>", headers = headersOf(HttpHeaders.ContentType, "text/html")) }

        assertError(DataError.Serialization) { source.moviePage(MovieCategory.UPCOMING, 1) }
    }

    @Test
    fun mapsTransportFailureToNetworkError() = runTest {
        val source = tmdb { throw IOException("connection refused") }

        assertError(DataError.Network) { source.moviePage(MovieCategory.NOW_PLAYING, 1) }
    }

    @Test
    fun mapsUnexpectedExceptionsToUnknownInsteadOfCrashing() = runTest {
        val source = tmdb { throw IllegalStateException("engine closed") }

        assertError(DataError.Unknown("engine closed")) { source.moviePage(MovieCategory.NOW_PLAYING, 1) }
    }

    @Test
    fun backendUsesVersionedApiAndLowercaseCategory() = runTest {
        val source = BackendMovieRemoteDataSource(
            createHttpClient(engine { respond("""{"page":1,"totalPages":1,"results":[]}""", headers = jsonHeaders) }),
            baseUrl = "http://localhost:8080/",
            language = "pl-PL",
        )

        source.moviePage(MovieCategory.NOW_PLAYING, 1)

        val url = requests.single().url
        assertEquals("/api/v1/movies", url.encodedPath)
        assertEquals("now_playing", url.parameters["category"])
        assertEquals("pl-PL", url.parameters["language"])
    }

    @Test
    fun backendFavoriteWritesAreIdempotent() = runTest {
        val source = BackendFavoritesRemoteDataSource(
            createHttpClient(
                engine { request ->
                    when (request.method) {
                        HttpMethod.Post -> respond("{}", HttpStatusCode.Conflict, jsonHeaders)
                        else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders)
                    }
                },
            ),
            baseUrl = "http://localhost:8080",
        )

        assertEquals(AddFavoriteOutcome.ADDED, source.add("user", 1))
        source.remove("user", 1)

        assertEquals("/api/v1/users/user/favorites", requests[0].url.encodedPath)
        assertEquals("/api/v1/users/user/favorites/1", requests[1].url.encodedPath)
    }

    @Test
    fun backendFavoriteWriteSurfacesServerErrors() = runTest {
        val source = BackendFavoritesRemoteDataSource(
            createHttpClient(engine { respond("{}", HttpStatusCode.InternalServerError, jsonHeaders) }),
            baseUrl = "http://localhost:8080",
        )

        assertError(DataError.Server(500)) { source.add("user", 1) }
    }

    @Test
    fun backendFavoriteAddTellsDefinitiveRejectionsFromOtherFailures() = runTest {
        var status = HttpStatusCode.NotFound
        val source = BackendFavoritesRemoteDataSource(
            createHttpClient(engine { respond("{}", status, jsonHeaders) }),
            baseUrl = "http://localhost:8080",
        )

        for (rejected in listOf(
            HttpStatusCode.BadRequest,
            HttpStatusCode.NotFound,
            HttpStatusCode.UnprocessableEntity,
        )) {
            status = rejected
            assertEquals(AddFavoriteOutcome.REJECTED, source.add("user", 1), "$rejected")
        }
        status = HttpStatusCode.Unauthorized
        assertError(DataError.Unauthorized) { source.add("user", 1) }
        status = HttpStatusCode.TooManyRequests
        assertError(DataError.Client(429)) { source.add("user", 1) }
        status = HttpStatusCode.MethodNotAllowed
        assertError(DataError.Client(405)) { source.add("user", 1) }
        assertError(DataError.Client(405)) { source.remove("user", 1) }
    }
}

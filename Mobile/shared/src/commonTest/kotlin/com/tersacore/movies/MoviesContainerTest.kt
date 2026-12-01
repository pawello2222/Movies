package com.tersacore.movies

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.AppHealth
import com.tersacore.movies.platform.AppConfig
import com.tersacore.movies.presentation.movielist.ListStatus
import com.tersacore.movies.presentation.movielist.MovieListState
import com.tersacore.movies.support.RecordingErrorReporter
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** The container wires failover and app health differently for each configuration. */
class MoviesContainerTest {
    private val backendUrl = "http://backend.test"
    private val requestedHosts = mutableListOf<String>()

    private fun TestScope.container(
        config: AppConfig,
        backendStatus: HttpStatusCode = HttpStatusCode.OK,
    ): MoviesContainer {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val engineConfig = MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler { request ->
                requestedHosts += request.url.host
                if (request.url.host == "backend.test") {
                    respond(
                        """{"page":1,"totalPages":1,"results":[{"id":1,"title":"From backend"}]}""",
                        backendStatus,
                        json,
                    )
                } else {
                    respond(
                        """{"page":1,"total_pages":1,"results":[{"id":2,"title":"From TMDB"}]}""",
                        HttpStatusCode.OK,
                        json,
                    )
                }
            }
        }
        return MoviesContainer.create(
            config = config,
            engineFactory = { MockEngine(engineConfig) },
            driver = createTestDriver(),
            errorReporter = RecordingErrorReporter(),
            mainDispatcher = dispatcher,
            ioDispatcher = dispatcher,
            clock = TestClock(),
        )
    }

    private suspend fun MoviesContainer.loadedList(): MovieListState {
        val store = movieListStore().also { it.start() }
        return store.state.first { !it.isReloading }.also { store.close() }
    }

    private fun MoviesContainer.health(): AppHealth {
        val store = appStatusStore().also { it.start() }
        return store.state.value.health.also { store.close() }
    }

    @Test
    fun backendAndTmdbFailOverToTmdbInLimitedMode() = runTest {
        val container = container(AppConfig(backendUrl, "token"), backendStatus = HttpStatusCode.ServiceUnavailable)

        val list = container.loadedList()

        assertEquals(listOf("From TMDB"), list.items.map { it.movie.title })
        assertEquals(listOf("backend.test", "api.themoviedb.org"), requestedHosts)
        assertEquals(AppHealth.LIMITED, container.health())
        container.close()
    }

    @Test
    fun aHealthyBackendIsUsedFirst() = runTest {
        val container = container(AppConfig(backendUrl, "token"))

        assertEquals(listOf("From backend"), container.loadedList().items.map { it.movie.title })
        assertEquals(AppHealth.NORMAL, container.health())
        container.close()
    }

    @Test
    fun tmdbOnlyIsNormalMode() = runTest {
        val container = container(AppConfig(backendBaseUrl = " ", tmdbAccessToken = "token"))

        assertEquals(listOf("From TMDB"), container.loadedList().items.map { it.movie.title })
        assertEquals(AppHealth.NORMAL, container.health())
        container.close()
    }

    @Test
    fun withoutAnySourceTheListSaysSo() = runTest {
        val container = container(AppConfig(backendBaseUrl = null, tmdbAccessToken = null))

        assertEquals(ListStatus.FirstPageFailed(DataError.NotConfigured), container.loadedList().status)
        assertEquals(emptyList(), requestedHosts)
        assertEquals(AppHealth.NORMAL, container.health())
        container.close()
    }
}

package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.platform.ConnectivityMonitor

/**
 * Tries [primary] (the backend) and falls back to [fallback] (TMDB) so the app never hard-depends on the backend.
 *
 * - Any primary error is retried on the fallback, so an incomplete backend (missing route, wrong payload) still works.
 * - Only infrastructure errors trip the circuit in [health]; a 404 is a real answer and leaves the backend healthy.
 * - While offline nothing is tripped: both sources would fail and the backend is not to blame.
 */
internal class FailoverMovieDataSource(
    private val primary: MovieRemoteDataSource,
    private val fallback: MovieRemoteDataSource,
    private val health: SourceHealthTracker,
    private val connectivity: ConnectivityMonitor,
) : MovieRemoteDataSource {

    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage =
        withFailover { it.moviePage(category, page) }

    override suspend fun movieDetails(id: Int): MovieDetails =
        withFailover { it.movieDetails(id) }

    private suspend fun <T> withFailover(call: suspend (MovieRemoteDataSource) -> T): T {
        if (!health.shouldTryBackend()) return call(fallback)
        return try {
            call(primary).also { health.recordSuccess() }
        } catch (e: DataException) {
            if (!connectivity.isOnline.value) throw e
            if (e.error.tripsCircuit) health.recordFailure()
            call(fallback)
        }
    }
}

/** Errors that mean "the backend is unhealthy", as opposed to a valid negative answer. */
internal val DataError.tripsCircuit: Boolean
    get() = when (this) {
        DataError.NotFound -> false
        DataError.Network,
        DataError.Timeout,
        DataError.Unauthorized,
        DataError.Serialization,
        DataError.NotConfigured,
        is DataError.Server,
        is DataError.Client,
        is DataError.Unknown,
        -> true
    }

/** Used when neither a backend URL nor a TMDB token is configured. */
internal object UnconfiguredMovieDataSource : MovieRemoteDataSource {
    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage =
        throw DataException(DataError.NotConfigured)

    override suspend fun movieDetails(id: Int): MovieDetails = throw DataException(DataError.NotConfigured)
}

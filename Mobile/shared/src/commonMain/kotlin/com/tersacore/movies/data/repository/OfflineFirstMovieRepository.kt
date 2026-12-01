package com.tersacore.movies.data.repository

import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.toCachedMovie
import com.tersacore.movies.data.local.toDomain
import com.tersacore.movies.data.local.toDomainMovie
import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.domain.repository.CachedListing
import com.tersacore.movies.domain.repository.MovieRepository
import com.tersacore.movies.platform.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Network-backed catalog with a SQLDelight cache that keeps lists and details available offline. */
internal class OfflineFirstMovieRepository(
    private val remote: MovieRemoteDataSource,
    private val database: MoviesDatabase,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
    private val freshnessMillis: Long = DEFAULT_FRESHNESS_MILLIS,
) : MovieRepository {

    override suspend fun cachedListing(category: MovieCategory): CachedListing? = withContext(ioDispatcher) {
        val state = database.categoryEntryQueries.selectState(category.name).executeAsOneOrNull()
            ?: return@withContext null
        val movies = database.categoryEntryQueries.moviesForCategory(category.name).executeAsList().map { it.toDomain() }
        if (movies.isEmpty()) return@withContext null
        CachedListing(
            movies = movies,
            lastPage = state.last_page.toInt(),
            totalPages = state.total_pages.toInt(),
            fetchedAtEpochMillis = state.fetched_at,
        )
    }

    override suspend fun fetchPage(category: MovieCategory, page: Int): MoviePage {
        val result = remote.moviePage(category, page)
        withContext(ioDispatcher) { store(category, result) }
        return result
    }

    override suspend fun cachedMovie(id: Int): Movie? = withContext(ioDispatcher) {
        database.cachedMovieQueries.selectById(id.toLong()).executeAsOneOrNull()?.toDomain()
            ?: database.favoriteQueries.selectById(id.toLong()).executeAsOneOrNull()?.toDomainMovie()
    }

    override suspend fun fetchDetails(id: Int): MovieDetails {
        val details = remote.movieDetails(id)
        withContext(ioDispatcher) {
            val isCached = database.cachedMovieQueries.selectById(id.toLong()).executeAsOneOrNull() != null
            if (isCached) database.cachedMovieQueries.upsert(details.movie.toCachedMovie())
        }
        return details
    }

    override fun isFresh(fetchedAtEpochMillis: Long): Boolean =
        clock.nowEpochMillis() - fetchedAtEpochMillis < freshnessMillis

    private fun store(category: MovieCategory, page: MoviePage) {
        database.transaction {
            val queries = database.categoryEntryQueries
            if (page.page == 1) queries.clearCategory(category.name)
            var position = queries.maxPosition(category.name).executeAsOne().max_position ?: -1L
            page.movies.forEach { movie ->
                database.cachedMovieQueries.upsert(movie.toCachedMovie())
                position += 1
                queries.insertEntry(category.name, position, movie.id.toLong())
            }
            queries.upsertState(category.name, page.page.toLong(), page.totalPages.toLong(), clock.nowEpochMillis())
            if (page.page == 1) database.cachedMovieQueries.deleteOrphans()
        }
    }

    companion object {
        const val DEFAULT_FRESHNESS_MILLIS: Long = 60 * 60 * 1000
    }
}

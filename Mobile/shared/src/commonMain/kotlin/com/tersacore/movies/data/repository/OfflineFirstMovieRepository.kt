package com.tersacore.movies.data.repository

import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.storageCall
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

/** Network-backed catalog with a SQLDelight cache that keeps lists and details available offline. */
internal class OfflineFirstMovieRepository(
    private val remote: MovieRemoteDataSource,
    private val database: MoviesDatabase,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
    private val freshnessMillis: Long = DEFAULT_FRESHNESS_MILLIS,
) : MovieRepository {

    override suspend fun cachedListing(category: MovieCategory): CachedListing? = storageCall(ioDispatcher) {
        val queries = database.categoryEntryQueries
        val state = queries.selectState(category.name).executeAsOneOrNull() ?: return@storageCall null
        val movies = queries.moviesForCategory(category.name).executeAsList().map { it.toDomain() }
        if (movies.isEmpty()) return@storageCall null
        CachedListing(
            movies = movies,
            lastPage = state.last_page.toInt(),
            totalPages = state.total_pages.toInt(),
            fetchedAtEpochMillis = state.fetched_at,
        )
    }

    override suspend fun fetchPage(category: MovieCategory, page: Int): MoviePage {
        val result = remote.moviePage(category, page)
        storageCall(ioDispatcher) { store(category, result) }
        return result
    }

    override suspend fun cachedMovie(id: Int): Movie? = storageCall(ioDispatcher) {
        database.cachedMovieQueries.selectById(id.toLong()).executeAsOneOrNull()?.toDomain()
            ?: database.favoriteQueries.selectById(id.toLong()).executeAsOneOrNull()?.toDomainMovie()
    }

    override suspend fun fetchDetails(id: Int): MovieDetails {
        val details = remote.movieDetails(id)
        storageCall(ioDispatcher) {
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
            val isFirstPage = page.page == 1
            if (isFirstPage) queries.clearCategory(category.name)
            var position = queries.maxPosition(category.name).executeAsOne().max_position ?: -1L
            page.movies.forEach { movie ->
                database.cachedMovieQueries.upsert(movie.toCachedMovie())
                position += 1
                queries.insertEntry(category.name, position, movie.id.toLong())
            }
            val hasState = queries.selectState(category.name).executeAsOneOrNull() != null
            if (isFirstPage || !hasState) {
                queries.upsertState(category.name, page.page.toLong(), page.totalPages.toLong(), clock.nowEpochMillis())
            } else {
                queries.updateProgress(page.page.toLong(), page.totalPages.toLong(), category.name)
            }
            if (isFirstPage) database.cachedMovieQueries.deleteOrphans()
        }
    }

    companion object {
        const val DEFAULT_FRESHNESS_MILLIS: Long = 60 * 60 * 1000
    }
}

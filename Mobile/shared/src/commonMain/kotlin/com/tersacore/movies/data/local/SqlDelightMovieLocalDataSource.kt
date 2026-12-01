package com.tersacore.movies.data.local

import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.mapper.toCachedMovie
import com.tersacore.movies.data.local.mapper.toDomain
import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MoviePage
import kotlinx.coroutines.CoroutineDispatcher

/** [MovieLocalDataSource] over SQLDelight: movie snapshots plus each category's order and paging state. */
internal class SqlDelightMovieLocalDataSource(
    private val database: MoviesDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : MovieLocalDataSource {

    override suspend fun listing(category: MovieCategory): CachedListing? = safeStorageCall(ioDispatcher) {
        val queries = database.categoryEntryQueries
        val state = queries.selectState(category.name).executeAsOneOrNull()
        val movies = queries.moviesForCategory(category.name).executeAsList().map { it.toDomain() }
        if (state == null || movies.isEmpty()) {
            null
        } else {
            CachedListing(
                movies = movies,
                lastPage = state.last_page.toInt(),
                totalPages = state.total_pages.toInt(),
                fetchedAtEpochMillis = state.fetched_at,
            )
        }
    }

    override suspend fun savePage(category: MovieCategory, page: MoviePage, fetchedAt: Long) =
        safeStorageCall(ioDispatcher) {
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
                    queries.upsertState(category.name, page.page.toLong(), page.totalPages.toLong(), fetchedAt)
                } else {
                    // Later pages extend the listing without making page 1 any fresher.
                    queries.updateProgress(page.page.toLong(), page.totalPages.toLong(), category.name)
                }
                if (isFirstPage) database.cachedMovieQueries.deleteOrphans()
            }
        }

    override suspend fun movie(id: Int): Movie? = safeStorageCall(ioDispatcher) {
        database.cachedMovieQueries.selectById(id.toLong()).executeAsOneOrNull()?.toDomain()
    }

    override suspend fun updateIfCached(movie: Movie) = safeStorageCall(ioDispatcher) {
        val isCached = database.cachedMovieQueries.selectById(movie.id.toLong()).executeAsOneOrNull() != null
        if (isCached) database.cachedMovieQueries.upsert(movie.toCachedMovie())
    }
}

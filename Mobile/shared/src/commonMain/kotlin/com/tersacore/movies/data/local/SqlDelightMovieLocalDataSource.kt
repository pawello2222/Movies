package com.tersacore.movies.data.local

import app.cash.sqldelight.coroutines.asFlow
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.mapper.toCachedMovie
import com.tersacore.movies.data.local.mapper.toDomain
import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MoviePage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** [MovieLocalDataSource] over SQLDelight: movie snapshots plus each category's order and paging state. */
internal class SqlDelightMovieLocalDataSource(
    private val database: MoviesDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : MovieLocalDataSource {
    private val entries get() = database.categoryEntryQueries
    private val movies get() = database.cachedMovieQueries

    // Either query changing re-reads both in one transaction, so an emission never pairs new paging state with old
    // movies (or the other way round), and a page that adds no movies still updates the paging state.
    override fun listing(category: MovieCategory): Flow<CachedListing?> =
        merge(entries.selectState(category.name).asFlow(), entries.moviesForCategory(category.name).asFlow())
            .conflate()
            .map { readListing(category) }
            .distinctUntilChanged()

    private suspend fun readListing(category: MovieCategory): CachedListing? = safeStorageCall(ioDispatcher) {
        database.transactionWithResult {
            entries.selectState(category.name).executeAsOneOrNull()?.let { state ->
                CachedListing(
                    movies = entries.moviesForCategory(category.name).executeAsList().map { it.toDomain() },
                    lastPage = state.last_page.toInt(),
                    totalPages = state.total_pages.toInt(),
                    fetchedAtEpochMillis = state.fetched_at,
                )
            }
        }
    }

    override suspend fun replaceListing(category: MovieCategory, pages: List<MoviePage>, fetchedAt: Long) =
        safeStorageCall(ioDispatcher) {
            val last = pages.lastOrNull() ?: return@safeStorageCall
            database.transaction {
                entries.clearCategory(category.name)
                insertEntries(category, pages.flatMap { it.movies }, firstPosition = 0)
                entries.upsertState(category.name, last.page.toLong(), last.totalPages.toLong(), fetchedAt)
                movies.deleteOrphans()
            }
        }

    override suspend fun appendPage(category: MovieCategory, page: MoviePage): Boolean = safeStorageCall(ioDispatcher) {
        database.transactionWithResult {
            val state = entries.selectState(category.name).executeAsOneOrNull()
            val follows = state != null && page.page.toLong() == state.last_page + 1
            if (follows) {
                val next = (entries.maxPosition(category.name).executeAsOne().max_position ?: -1L) + 1
                insertEntries(category, page.movies, firstPosition = next)
                // Later pages extend the listing without making page 1 any fresher.
                entries.updateProgress(page.page.toLong(), page.totalPages.toLong(), category.name)
            }
            follows
        }
    }

    /** A movie already listed in [category] keeps its first position (the entry insert is ignored). */
    private fun insertEntries(category: MovieCategory, list: List<Movie>, firstPosition: Long) {
        list.forEachIndexed { index, movie ->
            movies.upsert(movie.toCachedMovie())
            entries.insertEntry(category.name, firstPosition + index, movie.id.toLong())
        }
    }

    override suspend fun movie(id: Int): Movie? = safeStorageCall(ioDispatcher) {
        movies.selectById(id.toLong()).executeAsOneOrNull()?.toDomain()
    }

    override suspend fun updateIfCached(movie: Movie) = safeStorageCall(ioDispatcher) {
        database.transaction {
            if (movies.selectById(movie.id.toLong()).executeAsOneOrNull() != null) movies.upsert(movie.toCachedMovie())
        }
    }
}

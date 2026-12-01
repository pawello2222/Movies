package com.tersacore.movies.favorites

import com.tersacore.movies.movies.Language
import com.tersacore.movies.movies.MovieCatalogUnavailableException
import com.tersacore.movies.movies.MovieService
import java.time.Clock
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.slf4j.LoggerFactory
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service

/**
 * Adds, reads, lists and removes favorites. Adding snapshots the movie from the (cached) catalog, which also turns
 * movie ids TMDB doesn't know into a 404.
 *
 * Favorites don't depend on TMDB being up: when the catalog is unavailable, the favorite is still added, with a
 * pending snapshot that [FavoriteSnapshotFiller] fills in later.
 */
@Service
class FavoriteService(
    private val repository: FavoriteRepository,
    private val movieService: MovieService,
    private val clock: Clock,
) {

    fun favorites(userId: UUID): List<Favorite> = repository.findAllByUserIdNewestFirst(userId)

    fun favorite(userId: UUID, movieId: Int): Favorite =
        repository.findById(FavoriteId(userId, movieId)) ?: throw FavoriteNotFoundException(userId, movieId)

    fun add(userId: UUID, movieId: Int): Favorite {
        val id = FavoriteId(userId, movieId)
        if (repository.existsById(id)) throw FavoriteAlreadyExistsException(userId, movieId)

        val favorite = Favorite(
            id = id,
            snapshot = snapshotOrPending(movieId),
            // PostgreSQL stores microseconds; truncating keeps the returned value equal to the stored one.
            createdAt = clock.instant().truncatedTo(ChronoUnit.MICROS),
        )
        return try {
            repository.insert(favorite)
        } catch (ex: DuplicateKeyException) {
            // A concurrent request added the same favorite between the check and the insert.
            throw FavoriteAlreadyExistsException(userId, movieId, ex)
        }
    }

    fun remove(userId: UUID, movieId: Int) {
        if (!repository.deleteByUserIdAndMovieId(userId, movieId)) throw FavoriteNotFoundException(userId, movieId)
    }

    /**
     * The movie's snapshot, or `null` (pending) when the catalog is unavailable. An unknown movie still fails with
     * [com.tersacore.movies.movies.MovieNotFoundException].
     */
    private fun snapshotOrPending(movieId: Int): MovieSnapshot? = try {
        MovieSnapshot.of(movieService.movieDetails(movieId, Language.DEFAULT).summary)
    } catch (ex: MovieCatalogUnavailableException) {
        log.warn("Movie catalog unavailable ({}); adding movie {} with a pending snapshot", ex.statusCode, movieId)
        null
    }

    private companion object {
        val log = LoggerFactory.getLogger(FavoriteService::class.java)
    }
}

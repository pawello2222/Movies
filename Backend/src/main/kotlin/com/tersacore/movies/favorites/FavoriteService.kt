package com.tersacore.movies.favorites

import com.tersacore.movies.movies.Language
import com.tersacore.movies.movies.MovieService
import java.time.Clock
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.springframework.dao.DuplicateKeyException
import org.springframework.stereotype.Service

/**
 * Adds, reads, lists and removes favorites. Adding snapshots the movie from the (cached) catalog,
 * which also turns unknown movie ids into a 404.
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

        val movie = movieService.movieDetails(movieId, Language.DEFAULT).summary
        val favorite = Favorite(
            id = id,
            title = movie.title,
            overview = movie.overview,
            posterPath = movie.posterPath,
            backdropPath = movie.backdropPath,
            releaseDate = movie.releaseDate,
            voteAverage = movie.voteAverage,
            voteCount = movie.voteCount,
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
}

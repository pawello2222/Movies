package com.tersacore.movies.favorites

import com.tersacore.movies.movies.Language
import com.tersacore.movies.movies.MovieCatalogUnavailableException
import com.tersacore.movies.movies.MovieNotFoundException
import com.tersacore.movies.movies.MovieService
import jakarta.validation.constraints.Positive
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.validation.annotation.Validated

/** How often pending favorite snapshots are filled in, and how many movies one run looks up at most. */
@Validated
@ConfigurationProperties("movies.favorites.snapshot-fill")
data class SnapshotFillProperties(val interval: Duration, @field:Positive val batchSize: Int)

/** Outcome of one [FavoriteSnapshotFiller.fillPendingSnapshots] run, counted in movies. */
data class SnapshotFillResult(
    val filled: Int,
    val removed: Int,
    val failed: Int,
    /** The run stopped early because the catalog failed several movies in a row. */
    val catalogUnavailable: Boolean,
)

/**
 * Fills in the snapshots of favorites that were added while TMDB was unavailable.
 *
 * Each run looks up the movies waiting longest (through the cached catalog). A catalog failure only skips that movie,
 * so one movie TMDB keeps failing on can't block the others; after [MAX_CONSECUTIVE_FAILURES] failures in a row the
 * catalog counts as down and the run stops, so an outage costs a few TMDB calls per run. A movie TMDB doesn't know is removed from the favorites waiting for it:
 * adding it while TMDB was up would have been answered with 404, and clients treat such favorites as rejected.
 *
 * It runs in the background rather than when favorites are listed, so listing never waits for TMDB.
 */
@Component
class FavoriteSnapshotFiller(
    private val repository: FavoriteRepository,
    private val movieService: MovieService,
    private val properties: SnapshotFillProperties,
) {

    @Scheduled(
        fixedDelayString = "\${movies.favorites.snapshot-fill.interval}",
        initialDelayString = "\${movies.favorites.snapshot-fill.interval}",
    )
    fun fillOnSchedule() {
        val result = fillPendingSnapshots()
        if (result.filled > 0 || result.removed > 0) log.info("Pending favorite snapshots: {}", result)
    }

    fun fillPendingSnapshots(): SnapshotFillResult {
        var filled = 0
        var removed = 0
        var failed = 0
        var consecutiveFailures = 0
        for (movieId in repository.findMovieIdsWithPendingSnapshot(properties.batchSize)) {
            val outcome = fill(movieId)
            consecutiveFailures = if (outcome == Outcome.CATALOG_UNAVAILABLE) consecutiveFailures + 1 else 0
            when (outcome) {
                Outcome.FILLED -> filled++
                Outcome.REMOVED -> removed++
                Outcome.SKIPPED, Outcome.CATALOG_UNAVAILABLE -> failed++
            }
            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                return SnapshotFillResult(filled, removed, failed, catalogUnavailable = true)
            }
        }
        return SnapshotFillResult(filled, removed, failed, catalogUnavailable = false)
    }

    private fun fill(movieId: Int): Outcome = try {
        val snapshot = MovieSnapshot.of(movieService.movieDetails(movieId, Language.DEFAULT).summary)
        with(snapshot) {
            repository.fillPendingSnapshots(
                movieId,
                title,
                overview,
                posterPath,
                backdropPath,
                releaseDate,
                voteAverage,
                voteCount,
            )
        }
        Outcome.FILLED
    } catch (_: MovieNotFoundException) {
        val deleted = repository.deletePendingSnapshots(movieId)
        log.info("Removed {} pending favorite(s) of movie {}, which TMDB doesn't know", deleted, movieId)
        Outcome.REMOVED
    } catch (ex: MovieCatalogUnavailableException) {
        log.warn("Movie catalog failed for movie {} ({}); its snapshot waits for a later run", movieId, ex.statusCode)
        Outcome.CATALOG_UNAVAILABLE
    } catch (ex: RuntimeException) {
        // One unexpected failure must not block the movies queued after it.
        log.error("Could not fill the pending favorite snapshots of movie {}", movieId, ex)
        Outcome.SKIPPED
    }

    private enum class Outcome { FILLED, REMOVED, SKIPPED, CATALOG_UNAVAILABLE }

    private companion object {
        const val MAX_CONSECUTIVE_FAILURES = 3
        val log = LoggerFactory.getLogger(FavoriteSnapshotFiller::class.java)
    }
}

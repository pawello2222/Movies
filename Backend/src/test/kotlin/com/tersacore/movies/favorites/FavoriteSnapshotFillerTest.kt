package com.tersacore.movies.favorites

import com.tersacore.movies.movies.Language
import com.tersacore.movies.movies.MovieDetails
import com.tersacore.movies.movies.MovieNotFoundException
import com.tersacore.movies.movies.MovieService
import com.tersacore.movies.movies.MovieSummary
import com.tersacore.movies.movies.tmdb.TmdbUnavailableException
import java.time.Duration
import java.time.LocalDate
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify

class FavoriteSnapshotFillerTest {

    private val repository = mock(FavoriteRepository::class.java)
    private val movieService = mock(MovieService::class.java)
    private val filler =
        FavoriteSnapshotFiller(repository, movieService, SnapshotFillProperties(Duration.ofMinutes(1), 3))

    @Test
    fun `fills every pending movie in the batch`() {
        given(repository.findMovieIdsWithPendingSnapshot(3)).willReturn(listOf(550, 680))
        given(movieService.movieDetails(550, Language.DEFAULT)).willReturn(details(550))
        given(movieService.movieDetails(680, Language.DEFAULT)).willReturn(details(680))

        assertThat(filler.fillPendingSnapshots()).isEqualTo(SnapshotFillResult(2, 0, 0, catalogUnavailable = false))

        verify(
            repository,
        ).fillPendingSnapshots(550, "Movie 550", "", "/p.jpg", null, LocalDate.of(1999, 10, 15), 8.4, 9)
        verify(
            repository,
        ).fillPendingSnapshots(680, "Movie 680", "", "/p.jpg", null, LocalDate.of(1999, 10, 15), 8.4, 9)
    }

    @Test
    fun `removes pending favorites of a movie TMDB doesn't know and carries on`() {
        given(repository.findMovieIdsWithPendingSnapshot(3)).willReturn(listOf(999, 550))
        given(movieService.movieDetails(999, Language.DEFAULT)).willThrow(MovieNotFoundException(999))
        given(movieService.movieDetails(550, Language.DEFAULT)).willReturn(details(550))

        assertThat(filler.fillPendingSnapshots()).isEqualTo(SnapshotFillResult(1, 1, 0, catalogUnavailable = false))

        verify(repository).deletePendingSnapshots(999)
        verify(repository, never()).deletePendingSnapshots(550)
    }

    @Test
    fun `a catalog failure on one movie doesn't block the movies queued after it`() {
        given(repository.findMovieIdsWithPendingSnapshot(3)).willReturn(listOf(550, 680))
        given(movieService.movieDetails(550, Language.DEFAULT)).willThrow(TmdbUnavailableException())
        given(movieService.movieDetails(680, Language.DEFAULT)).willReturn(details(680))

        assertThat(filler.fillPendingSnapshots()).isEqualTo(SnapshotFillResult(1, 0, 1, catalogUnavailable = false))

        verify(repository, never()).deletePendingSnapshots(anyInt())
    }

    @Test
    fun `stops after consecutive catalog failures and keeps the snapshots pending`() {
        given(repository.findMovieIdsWithPendingSnapshot(5)).willReturn(listOf(1, 2, 3, 4))
        for (id in 1..3) given(movieService.movieDetails(id, Language.DEFAULT)).willThrow(TmdbUnavailableException())
        val filler = FavoriteSnapshotFiller(repository, movieService, SnapshotFillProperties(Duration.ofMinutes(1), 5))

        assertThat(filler.fillPendingSnapshots()).isEqualTo(SnapshotFillResult(0, 0, 3, catalogUnavailable = true))

        verify(movieService, never()).movieDetails(4, Language.DEFAULT)
        verify(repository, never()).deletePendingSnapshots(anyInt())
    }

    @Test
    fun `skips a movie that fails unexpectedly without blocking the rest`() {
        given(repository.findMovieIdsWithPendingSnapshot(3)).willReturn(listOf(550, 680))
        given(movieService.movieDetails(550, Language.DEFAULT)).willThrow(IllegalStateException("malformed"))
        given(movieService.movieDetails(680, Language.DEFAULT)).willReturn(details(680))

        assertThat(filler.fillPendingSnapshots()).isEqualTo(SnapshotFillResult(1, 0, 1, catalogUnavailable = false))
    }

    private fun details(movieId: Int) = MovieDetails(
        summary = MovieSummary(
            id = movieId,
            title = "Movie $movieId",
            overview = "",
            releaseDate = LocalDate.of(1999, 10, 15),
            voteAverage = 8.4,
            voteCount = 9,
            posterPath = "/p.jpg",
            backdropPath = null,
        ),
        runtime = null,
        genres = emptyList(),
        tagline = null,
        trailer = null,
    )
}

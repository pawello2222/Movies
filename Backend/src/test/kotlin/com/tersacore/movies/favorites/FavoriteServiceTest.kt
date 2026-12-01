package com.tersacore.movies.favorites

import com.tersacore.movies.movies.Language
import com.tersacore.movies.movies.MovieDetails
import com.tersacore.movies.movies.MovieNotFoundException
import com.tersacore.movies.movies.MovieService
import com.tersacore.movies.movies.MovieSummary
import com.tersacore.movies.movies.tmdb.TmdbRateLimitedException
import com.tersacore.movies.movies.tmdb.TmdbTimeoutException
import com.tersacore.movies.movies.tmdb.TmdbUnavailableException
import java.net.SocketTimeoutException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatExceptionOfType
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.springframework.dao.DuplicateKeyException
import org.springframework.http.HttpStatus

class FavoriteServiceTest {

    private val repository = mock(FavoriteRepository::class.java)
    private val movieService = mock(MovieService::class.java)
    private val now = Instant.parse("2026-12-01T10:15:30.123456789Z")
    private val service = FavoriteService(repository, movieService, Clock.fixed(now, ZoneOffset.UTC))

    private val userId = UUID.fromString("3f0c2a8e-6a4e-4f7b-9a59-0c1d2e3f4a5b")
    private val id = FavoriteId(userId, 550)

    @Test
    fun `snapshots the movie in the default language`() {
        given(repository.existsById(id)).willReturn(false)
        given(movieService.movieDetails(550, Language.DEFAULT)).willReturn(details)
        given(repository.insert(expectedFavorite)).willReturn(expectedFavorite)

        assertThat(service.add(userId, 550)).isEqualTo(expectedFavorite)
    }

    @ParameterizedTest
    @MethodSource("catalogFailures")
    fun `adds the favorite with a pending snapshot when the catalog is unavailable`(failure: RuntimeException) {
        val pending = expectedFavorite.copy(snapshot = null)
        given(repository.existsById(id)).willReturn(false)
        given(movieService.movieDetails(550, Language.DEFAULT)).willThrow(failure)
        given(repository.insert(pending)).willReturn(pending)

        assertThat(service.add(userId, 550)).isEqualTo(pending)
    }

    @Test
    fun `rejects a movie unknown to TMDB with 404 and stores nothing`() {
        given(repository.existsById(id)).willReturn(false)
        given(movieService.movieDetails(550, Language.DEFAULT)).willThrow(MovieNotFoundException(550))

        assertThatExceptionOfType(MovieNotFoundException::class.java)
            .isThrownBy { service.add(userId, 550) }
            .satisfies({ assertThat(it.statusCode).isEqualTo(HttpStatus.NOT_FOUND) })
        verify(repository).existsById(id)
        verifyNoMoreInteractions(repository)
    }

    @Test
    fun `rejects an existing favorite with 409 without looking the movie up`() {
        given(repository.existsById(id)).willReturn(true)

        assertThatExceptionOfType(FavoriteAlreadyExistsException::class.java)
            .isThrownBy { service.add(userId, 550) }
            .satisfies({ assertThat(it.statusCode).isEqualTo(HttpStatus.CONFLICT) })
        verifyNoInteractions(movieService)
    }

    @Test
    fun `turns a concurrent duplicate insert into 409`() {
        val duplicate = DuplicateKeyException("favorite_pkey")
        given(repository.existsById(id)).willReturn(false)
        given(movieService.movieDetails(550, Language.DEFAULT)).willReturn(details)
        given(repository.insert(expectedFavorite)).willThrow(duplicate)

        assertThatExceptionOfType(FavoriteAlreadyExistsException::class.java)
            .isThrownBy { service.add(userId, 550) }
            .withCause(duplicate)
    }

    @Test
    fun `reading a missing favorite is a 404`() {
        given(repository.findById(id)).willReturn(null)

        assertThatExceptionOfType(FavoriteNotFoundException::class.java).isThrownBy { service.favorite(userId, 550) }
    }

    @Test
    fun `removing a missing favorite is a 404`() {
        given(repository.deleteByUserIdAndMovieId(userId, 550)).willReturn(false)

        assertThatExceptionOfType(FavoriteNotFoundException::class.java).isThrownBy { service.remove(userId, 550) }
    }

    private val details = MovieDetails(
        summary = MovieSummary(
            id = 550,
            title = "Fight Club",
            overview = "An insomniac and a soap salesman.",
            releaseDate = LocalDate.of(1999, 10, 15),
            voteAverage = 8.4,
            voteCount = 30126,
            posterPath = "/poster.jpg",
            backdropPath = "/backdrop.jpg",
        ),
        runtime = 139,
        genres = listOf("Drama"),
        tagline = null,
        trailer = null,
    )

    private val expectedFavorite = Favorite(
        id = id,
        snapshot = MovieSnapshot(
            title = "Fight Club",
            overview = "An insomniac and a soap salesman.",
            posterPath = "/poster.jpg",
            backdropPath = "/backdrop.jpg",
            releaseDate = LocalDate.of(1999, 10, 15),
            voteAverage = 8.4,
            voteCount = 30126,
        ),
        createdAt = Instant.parse("2026-12-01T10:15:30.123456Z"),
    )

    private companion object {
        @JvmStatic
        fun catalogFailures() = listOf(
            TmdbUnavailableException(),
            TmdbRateLimitedException(retryAfter = "10"),
            TmdbTimeoutException(SocketTimeoutException("read timed out")),
        )
    }
}

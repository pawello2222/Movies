package com.tersacore.movies.data.remote.backend

import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.model.Trailer
import kotlin.time.Instant

internal object BackendMapper {
    fun page(dto: BackendPageDto): MoviePage = MoviePage(
        page = dto.page,
        totalPages = dto.totalPages,
        movies = dto.results.map(::movie),
    )

    fun movie(dto: BackendMovieDto): Movie = Movie(
        id = dto.id,
        title = dto.title,
        overview = dto.overview,
        releaseDate = ReleaseDate.parse(dto.releaseDate),
        voteAverage = dto.voteAverage,
        voteCount = dto.voteCount,
        posterUrl = dto.posterUrl,
        backdropUrl = dto.backdropUrl,
    )

    fun details(dto: BackendDetailsDto): MovieDetails = MovieDetails(
        movie = Movie(
            id = dto.id,
            title = dto.title,
            overview = dto.overview,
            releaseDate = ReleaseDate.parse(dto.releaseDate),
            voteAverage = dto.voteAverage,
            voteCount = dto.voteCount,
            posterUrl = dto.posterUrl,
            backdropUrl = dto.backdropUrl,
        ),
        runtimeMinutes = dto.runtime?.takeIf { it > 0 },
        genres = dto.genres,
        tagline = dto.tagline?.takeIf { it.isNotBlank() },
        trailer = dto.trailer
            ?.takeIf { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
            ?.let { Trailer(name = it.name, youtubeKey = it.key) },
    )

    fun favorite(dto: BackendFavoriteDto): RemoteFavorite = RemoteFavorite(
        movieId = dto.movieId,
        title = dto.title,
        posterUrl = dto.posterUrl,
        releaseDate = dto.releaseDate,
        voteAverage = dto.voteAverage,
        addedAtEpochMillis = dto.addedAt?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() },
    )
}

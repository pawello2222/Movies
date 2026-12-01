package com.tersacore.movies.movies

import com.tersacore.movies.common.ImageUrlResolver
import org.springframework.stereotype.Component

/** Maps the movie domain model to API DTOs, resolving image paths to absolute URLs. */
@Component
class MovieDtoMapper(private val imageUrls: ImageUrlResolver) {

    fun toDto(page: MoviePage): MoviePageDto =
        MoviePageDto(
            page = page.page,
            totalPages = page.totalPages,
            totalResults = page.totalResults,
            results = page.results.map(::toDto),
        )

    fun toDto(movie: MovieSummary): MovieSummaryDto =
        MovieSummaryDto(
            id = movie.id,
            title = movie.title,
            overview = movie.overview,
            releaseDate = movie.releaseDate,
            voteAverage = movie.voteAverage,
            voteCount = movie.voteCount,
            posterUrl = imageUrls.posterUrl(movie.posterPath),
            backdropUrl = imageUrls.backdropUrl(movie.backdropPath),
        )

    fun toDto(details: MovieDetails): MovieDetailsDto {
        val movie = details.summary
        return MovieDetailsDto(
            id = movie.id,
            title = movie.title,
            overview = movie.overview,
            releaseDate = movie.releaseDate,
            voteAverage = movie.voteAverage,
            voteCount = movie.voteCount,
            posterUrl = imageUrls.posterUrl(movie.posterPath),
            backdropUrl = imageUrls.backdropUrl(movie.backdropPath),
            runtime = details.runtime,
            genres = details.genres,
            tagline = details.tagline,
            trailer = details.trailer?.let(::toDto),
        )
    }

    private fun toDto(trailer: Trailer): TrailerDto =
        TrailerDto(
            name = trailer.name,
            site = trailer.site,
            key = trailer.key,
            url = "$YOUTUBE_WATCH_URL${trailer.key}",
        )

    private companion object {
        const val YOUTUBE_WATCH_URL = "https://www.youtube.com/watch?v="
    }
}

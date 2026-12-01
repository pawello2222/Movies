package com.tersacore.movies.movies

import org.springframework.web.bind.annotation.RestController

@RestController
class MovieController(
    private val movieService: MovieService,
    private val mapper: MovieDtoMapper,
) : MovieApi {

    override fun listMovies(category: MovieCategory, page: Int, language: String): MoviePageDto =
        mapper.toDto(movieService.moviePage(category, page, language))

    override fun getMovie(movieId: Int, language: String): MovieDetailsDto =
        mapper.toDto(movieService.movieDetails(movieId, language))
}

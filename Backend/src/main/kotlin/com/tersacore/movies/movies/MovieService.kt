package com.tersacore.movies.movies

import com.tersacore.movies.common.CacheConfig
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Service

/** Movie catalog backed by TMDB. Results are cached per (category, page, language) and (movie id, language). */
@Service
class MovieService(private val tmdbClient: TmdbClient) {

    @Cacheable(CacheConfig.MOVIE_LISTS)
    fun moviePage(category: MovieCategory, page: Int, language: String): MoviePage =
        tmdbClient.moviePage(category, page, language)

    @Cacheable(CacheConfig.MOVIE_DETAILS)
    fun movieDetails(movieId: Int, language: String): MovieDetails =
        tmdbClient.movieDetails(movieId, language)
}

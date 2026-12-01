package com.tersacore.movies.movies

import com.tersacore.movies.common.CacheConfig
import com.tersacore.movies.movies.tmdb.TmdbClient
import org.springframework.cache.Cache
import org.springframework.cache.CacheManager
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Service

/**
 * Movie catalog backed by TMDB. Results are cached per (category, page, language) and (movie id, language).
 *
 * `sync = true` lets only one caller load a missing entry while concurrent callers for the same key wait for it,
 * so a burst of identical requests costs one TMDB call. Failures are never cached, with one exception: ids TMDB
 * doesn't know are remembered briefly in [CacheConfig.UNKNOWN_MOVIES], in any language.
 */
@Service
class MovieService(private val tmdbClient: TmdbClient, cacheManager: CacheManager) {

    private val unknownMovies: Cache = checkNotNull(cacheManager.getCache(CacheConfig.UNKNOWN_MOVIES)) {
        "Cache ${CacheConfig.UNKNOWN_MOVIES} is not configured"
    }

    @Cacheable(CacheConfig.MOVIE_LISTS, sync = true)
    fun moviePage(category: MovieCategory, page: Int, language: Language): MoviePage =
        tmdbClient.moviePage(category, page, language)

    @Cacheable(CacheConfig.MOVIE_DETAILS, sync = true)
    fun movieDetails(movieId: Int, language: Language): MovieDetails {
        if (unknownMovies.get(movieId) != null) throw MovieNotFoundException(movieId)
        return try {
            tmdbClient.movieDetails(movieId, language)
        } catch (ex: MovieNotFoundException) {
            unknownMovies.put(movieId, true)
            throw ex
        }
    }
}

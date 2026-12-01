package com.tersacore.movies.common

import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.cache.CacheManager
import org.springframework.cache.annotation.EnableCaching
import org.springframework.cache.caffeine.CaffeineCacheManager
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Duration

/** Time-to-live and size bound of each TMDB response cache. */
@ConfigurationProperties("movies.cache")
data class CacheProperties(
    val movieLists: Spec,
    val movieDetails: Spec,
) {
    data class Spec(val ttl: Duration, val maximumSize: Long)
}

/** Caffeine caches with a separate TTL per cache. Only the caches declared here exist. */
@EnableCaching
@Configuration(proxyBeanMethods = false)
class CacheConfig {

    @Bean
    fun cacheManager(properties: CacheProperties): CacheManager =
        CaffeineCacheManager().apply {
            setAllowNullValues(false)
            setCacheNames(emptyList())
            registerCustomCache(MOVIE_LISTS, properties.movieLists.toCache())
            registerCustomCache(MOVIE_DETAILS, properties.movieDetails.toCache())
        }

    private fun CacheProperties.Spec.toCache() =
        Caffeine.newBuilder()
            .expireAfterWrite(ttl)
            .maximumSize(maximumSize)
            .recordStats()
            .build<Any, Any>()

    companion object {
        const val MOVIE_LISTS = "movieLists"
        const val MOVIE_DETAILS = "movieDetails"
    }
}

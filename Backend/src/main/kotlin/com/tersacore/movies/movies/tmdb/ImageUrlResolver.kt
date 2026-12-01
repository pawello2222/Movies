package com.tersacore.movies.movies.tmdb

import org.springframework.stereotype.Component

/** Turns TMDB image paths (such as `/abc.jpg`) into absolute CDN URLs, so clients never deal with TMDB image config. */
@Component
class ImageUrlResolver(properties: TmdbProperties) {

    private val baseUrl = properties.imageBaseUrl.toString().trimEnd('/')

    fun posterUrl(path: String?): String? = imageUrl(POSTER_SIZE, path)

    fun backdropUrl(path: String?): String? = imageUrl(BACKDROP_SIZE, path)

    private fun imageUrl(size: String, path: String?): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$baseUrl/$size/${it.trimStart('/')}" }

    private companion object {
        const val POSTER_SIZE = "w500"
        const val BACKDROP_SIZE = "w1280"
    }
}

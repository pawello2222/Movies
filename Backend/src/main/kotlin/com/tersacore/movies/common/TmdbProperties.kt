package com.tersacore.movies.common

import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated
import java.net.URI
import java.time.Duration

/**
 * Connection settings for The Movie Database (TMDB) API.
 *
 * [apiKey] is the TMDB v4 read access token, sent as a bearer token. Startup fails when it is blank.
 */
@Validated
@ConfigurationProperties("tmdb")
data class TmdbProperties(
    @field:NotBlank(message = "must be set, for example through the TMDB_API_KEY environment variable")
    val apiKey: String,
    val baseUrl: URI,
    val imageBaseUrl: URI,
    val connectTimeout: Duration,
    val readTimeout: Duration,
) {
    override fun toString(): String =
        "TmdbProperties(apiKey=****, baseUrl=$baseUrl, imageBaseUrl=$imageBaseUrl, " +
            "connectTimeout=$connectTimeout, readTimeout=$readTimeout)"
}

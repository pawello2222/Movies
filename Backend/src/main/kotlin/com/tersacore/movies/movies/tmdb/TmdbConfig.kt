package com.tersacore.movies.movies.tmdb

import com.tersacore.movies.movies.tmdb.TmdbProperties
import java.net.http.HttpClient
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient

@Configuration(proxyBeanMethods = false)
class TmdbConfig {

    /** Closed by the container on shutdown, since [HttpClient] is [AutoCloseable]. */
    @Bean
    fun tmdbHttpClient(properties: TmdbProperties): HttpClient = HttpClient.newBuilder()
        .connectTimeout(properties.connectTimeout)
        .build()

    /**
     * The read timeout covers waiting for the response headers and, through Spring's JDK client, the body.
     * [BodyReadTimeoutInterceptor] makes an expired body read surface as a timeout (504) rather than an I/O error.
     */
    @Bean
    fun tmdbRestClient(
        builder: RestClient.Builder,
        tmdbHttpClient: HttpClient,
        properties: TmdbProperties,
    ): RestClient = builder
        .baseUrl(properties.baseUrl.toString())
        .requestFactory(
            JdkClientHttpRequestFactory(tmdbHttpClient).apply { setReadTimeout(properties.readTimeout) },
        )
        .requestInterceptor(BodyReadTimeoutInterceptor(properties.readTimeout))
        .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer ${properties.apiKey}")
        .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
        .build()
}

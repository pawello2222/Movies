package com.tersacore.movies.movies

import com.tersacore.movies.common.TmdbProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient
import java.net.http.HttpClient

@Configuration(proxyBeanMethods = false)
class TmdbConfig {

    /** Closed by the container on shutdown, since [HttpClient] is [AutoCloseable]. */
    @Bean
    fun tmdbHttpClient(properties: TmdbProperties): HttpClient =
        HttpClient.newBuilder()
            .connectTimeout(properties.connectTimeout)
            .build()

    @Bean
    fun tmdbRestClient(builder: RestClient.Builder, tmdbHttpClient: HttpClient, properties: TmdbProperties): RestClient =
        builder
            .baseUrl(properties.baseUrl.toString())
            .requestFactory(JdkClientHttpRequestFactory(tmdbHttpClient).apply { setReadTimeout(properties.readTimeout) })
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer ${properties.apiKey}")
            .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
            .build()
}

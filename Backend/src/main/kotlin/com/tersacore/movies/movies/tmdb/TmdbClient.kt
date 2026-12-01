package com.tersacore.movies.movies.tmdb

import com.tersacore.movies.movies.Language
import com.tersacore.movies.movies.MovieCategory
import com.tersacore.movies.movies.MovieDetails
import com.tersacore.movies.movies.MovieNotFoundException
import com.tersacore.movies.movies.MoviePage
import java.net.SocketTimeoutException
import java.net.http.HttpTimeoutException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.client.ClientHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body

/**
 * Reads movies from the TMDB v3 API and maps them to the domain model.
 *
 * Failures surface as problems: an unknown movie becomes [MovieNotFoundException], rate limiting (429) becomes
 * [TmdbRateLimitedException], timeouts become [TmdbTimeoutException], and anything else (including 401 for a bad
 * key) becomes [TmdbUnavailableException].
 */
@Component
class TmdbClient(private val tmdbRestClient: RestClient) {

    fun moviePage(category: MovieCategory, page: Int, language: Language): MoviePage =
        guarded("list ${category.apiValue} page $page") {
            tmdbRestClient.get()
                .uri("/movie/{category}?page={page}&language={language}", category.apiValue, page, language.tag)
                .retrieve()
                .onStatus(HttpStatusCode::isError) { _, response -> throw upstreamFailure(response) }
                .body<TmdbMoviePage>()
                ?.toDomain()
        }

    fun movieDetails(movieId: Int, language: Language): MovieDetails = guarded("details of movie $movieId") {
        tmdbRestClient.get()
            .uri(
                "/movie/{id}?language={language}&append_to_response=videos&include_video_language={videoLanguages}",
                movieId,
                language.tag,
                videoLanguages(language),
            )
            .retrieve()
            .onStatus({ it.isSameCodeAs(HttpStatus.NOT_FOUND) }) { _, _ -> throw MovieNotFoundException(movieId) }
            .onStatus(HttpStatusCode::isError) { _, response -> throw upstreamFailure(response) }
            .body<TmdbMovieDetails>()
            ?.toDomain()
    }

    private fun <T : Any> guarded(operation: String, call: () -> T?): T = try {
        call() ?: throw TmdbUnavailableException().also { log.warn("TMDB sent an empty body for {}", operation) }
    } catch (ex: RestClientException) {
        if (ex.isTimeout()) {
            log.warn("TMDB timed out for {}", operation)
            throw TmdbTimeoutException(ex)
        }
        log.warn("TMDB request for {} failed: {}", operation, ex.message)
        throw TmdbUnavailableException(ex)
    }

    private fun upstreamFailure(response: ClientHttpResponse): RuntimeException {
        val status = response.statusCode
        return when {
            status.isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS) -> {
                val retryAfter = response.headers.getFirst(HttpHeaders.RETRY_AFTER)?.takeIf(::isValidRetryAfter)
                log.warn("TMDB is rate limiting requests (429, Retry-After: {})", retryAfter)
                TmdbRateLimitedException(retryAfter)
            }

            status.isSameCodeAs(HttpStatus.UNAUTHORIZED) -> {
                log.error("TMDB rejected the access token (401); check TMDB_API_KEY")
                TmdbUnavailableException()
            }

            else -> {
                log.warn("TMDB answered with status {}", status.value())
                TmdbUnavailableException()
            }
        }
    }

    /** A timeout while waiting for the headers, or (through Spring's JDK client timeout handler) for the body. */
    private fun RestClientException.isTimeout(): Boolean = generateSequence<Throwable>(this) { it.cause }
        .any { it is SocketTimeoutException || it is HttpTimeoutException }

    /** Trailers are often only published in English, so English and language-less videos are always included. */
    private fun videoLanguages(language: Language): String =
        listOf(language.code, "en", "null").distinct().joinToString(",")

    private companion object {
        val log = LoggerFactory.getLogger(TmdbClient::class.java)

        /** `Retry-After` is either delta-seconds or an HTTP date (RFC 9110, section 10.2.3). */
        fun isValidRetryAfter(value: String): Boolean =
            (value.isNotEmpty() && value.all(Char::isDigit)) || isHttpDate(value)

        fun isHttpDate(value: String): Boolean =
            runCatching { ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME) }.isSuccess
    }
}

package com.tersacore.movies.movies

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.net.SocketTimeoutException
import java.net.http.HttpTimeoutException
import java.time.format.DateTimeParseException

/**
 * Reads movies from the TMDB v3 API and maps them to the domain model.
 *
 * Failures surface as problems: an unknown movie becomes [MovieNotFoundException], timeouts become
 * [TmdbTimeoutException], and anything else (including 401 for a bad key) becomes [TmdbUnavailableException].
 */
@Component
class TmdbClient(private val tmdbRestClient: RestClient) {

    fun moviePage(category: MovieCategory, page: Int, language: String): MoviePage =
        guarded("list ${category.apiValue} page $page") {
            tmdbRestClient.get()
                .uri("/movie/{category}?page={page}&language={language}", category.apiValue, page, language)
                .retrieve()
                .onStatus(HttpStatusCode::isError) { _, response -> throw upstreamFailure(response.statusCode) }
                .body<TmdbMoviePage>()
                ?.toDomain()
        }

    fun movieDetails(movieId: Int, language: String): MovieDetails =
        guarded("details of movie $movieId") {
            tmdbRestClient.get()
                .uri(
                    "/movie/{id}?language={language}&append_to_response=videos&include_video_language={videoLanguages}",
                    movieId,
                    language,
                    videoLanguages(language),
                )
                .retrieve()
                .onStatus({ it.value() == HttpStatus.NOT_FOUND.value() }) { _, _ -> throw MovieNotFoundException(movieId) }
                .onStatus(HttpStatusCode::isError) { _, response -> throw upstreamFailure(response.statusCode) }
                .body<TmdbMovieDetails>()
                ?.toDomain()
        }

    private fun <T : Any> guarded(operation: String, call: () -> T?): T =
        try {
            call() ?: throw TmdbUnavailableException().also { log.warn("TMDB sent an empty body for {}", operation) }
        } catch (ex: RestClientException) {
            if (ex.isTimeout()) {
                log.warn("TMDB timed out for {}", operation)
                throw TmdbTimeoutException(ex)
            }
            log.warn("TMDB request for {} failed: {}", operation, ex.message)
            throw TmdbUnavailableException(ex)
        } catch (ex: DateTimeParseException) {
            log.warn("TMDB sent an invalid date for {}: {}", operation, ex.parsedString)
            throw TmdbUnavailableException(ex)
        }

    private fun upstreamFailure(status: HttpStatusCode): TmdbUnavailableException {
        if (status.value() == HttpStatus.UNAUTHORIZED.value()) {
            log.error("TMDB rejected the access token (401); check TMDB_API_KEY")
        } else {
            log.warn("TMDB answered with status {}", status.value())
        }
        return TmdbUnavailableException()
    }

    private fun RestClientException.isTimeout(): Boolean =
        generateSequence<Throwable>(this) { it.cause }
            .any { it is SocketTimeoutException || it is HttpTimeoutException }

    /** Trailers are often only published in English, so English and language-less videos are always included. */
    private fun videoLanguages(language: String): String =
        listOf(language.substringBefore('-'), "en", "null").distinct().joinToString(",")

    private companion object {
        val log = LoggerFactory.getLogger(TmdbClient::class.java)
    }
}

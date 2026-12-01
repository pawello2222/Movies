package com.tersacore.movies.support

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.tersacore.movies.movies.Trailer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * A tiny local stand-in for the TMDB API, so full-stack tests exercise the real HTTP client without a TMDB key.
 * It knows the movies in [movies] (id to title); any other id gets TMDB's 404.
 *
 * [headerDelay] holds back the whole response and [bodyDelay] only its body (after the headers were sent), for
 * timeout tests. [failWith] makes every request fail with a status until it is cleared.
 */
class StubTmdbServer(
    private val movies: Map<Int, String>,
    private val headerDelay: Duration = Duration.ZERO,
    private val bodyDelay: Duration = Duration.ZERO,
) : AutoCloseable {

    private val executor: ExecutorService = Executors.newVirtualThreadPerTaskExecutor()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val requestCounts = ConcurrentHashMap<String, AtomicInteger>()
    private val failureStatus = AtomicReference<Int?>(null)

    val baseUrl: String
        get() = "http://localhost:${server.address.port}/3"

    init {
        server.executor = executor
        server.createContext("/3/movie/", ::handle)
        server.start()
    }

    fun requestCount(path: String): Int = requestCounts[path]?.get() ?: 0

    /** Answers every request with [status] (a TMDB error body), or normally again when [status] is null. */
    fun failWith(status: Int?) = failureStatus.set(status)

    override fun close() {
        server.stop(0)
        executor.close()
    }

    private fun handle(exchange: HttpExchange) {
        exchange.use {
            val path = it.requestURI.path
            requestCounts.computeIfAbsent(path) { AtomicInteger() }.incrementAndGet()
            val segment = path.removePrefix("/3/movie/")
            val movieId = segment.toIntOrNull()
            val failure = failureStatus.get()
            when {
                failure != null -> respond(it, failure, ERROR_JSON)
                segment in CATEGORIES -> respond(it, 200, pageJson())
                movieId != null && movieId in movies -> respond(it, 200, detailsJson(movieId, movies.getValue(movieId)))
                else -> respond(it, 404, NOT_FOUND_JSON)
            }
        }
    }

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        Thread.sleep(headerDelay)
        val bytes = body.toByteArray()
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { stream ->
            stream.flush()
            Thread.sleep(bodyDelay)
            stream.write(bytes)
        }
    }

    private fun pageJson(): String {
        val results = movies.map { (id, title) -> movieJson(id, title) }.joinToString(",")
        return """{"page":1,"total_pages":1,"total_results":${movies.size},"results":[$results]}"""
    }

    private fun movieJson(id: Int, title: String): String =
        """{"id":$id,"title":"$title","overview":"Overview of $title","release_date":"1999-10-15",""" +
            """"vote_average":8.4,"vote_count":100,"poster_path":"/poster-$id.jpg",""" +
            """"backdrop_path":"/backdrop-$id.jpg"}"""

    private fun detailsJson(id: Int, title: String): String = movieJson(id, title).removeSuffix("}") +
        ""","runtime":139,"genres":[{"id":18,"name":"Drama"}],"tagline":"","videos":{"results":[""" +
        """{"name":"Official Trailer","site":"YouTube","key":"trailer-$id","type":"Trailer","official":true}]}}"""

    private companion object {
        val CATEGORIES = setOf("now_playing", "upcoming", "top_rated")
        const val NOT_FOUND_JSON =
            """{"success":false,"status_code":34,"status_message":"The resource you requested could not be found."}"""
        const val ERROR_JSON = """{"success":false,"status_code":11,"status_message":"Internal error."}"""
    }
}

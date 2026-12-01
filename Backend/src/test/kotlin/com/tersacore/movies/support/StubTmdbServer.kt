package com.tersacore.movies.support

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * A tiny local stand-in for the TMDB API, so full-stack tests exercise the real HTTP client without a TMDB key.
 * It knows the movies in [movies] (id to title); any other id gets TMDB's 404.
 */
class StubTmdbServer(private val movies: Map<Int, String>) : AutoCloseable {

    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val requestCounts = ConcurrentHashMap<String, AtomicInteger>()

    val baseUrl: String
        get() = "http://localhost:${server.address.port}/3"

    init {
        server.createContext("/3/movie/", ::handle)
        server.start()
    }

    fun requestCount(path: String): Int = requestCounts[path]?.get() ?: 0

    override fun close() = server.stop(0)

    private fun handle(exchange: HttpExchange) {
        exchange.use {
            val path = it.requestURI.path
            requestCounts.computeIfAbsent(path) { AtomicInteger() }.incrementAndGet()
            val segment = path.removePrefix("/3/movie/")
            val movieId = segment.toIntOrNull()
            when {
                segment in CATEGORIES -> respond(it, 200, pageJson())
                movieId != null && movieId in movies -> respond(it, 200, detailsJson(movieId, movies.getValue(movieId)))
                else -> respond(it, 404, NOT_FOUND_JSON)
            }
        }
    }

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray()
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun pageJson(): String =
        """{"page":1,"total_pages":1,"total_results":${movies.size},"results":[${movies.map { (id, title) -> movieJson(id, title) }.joinToString(",")}]}"""

    private fun movieJson(id: Int, title: String): String =
        """{"id":$id,"title":"$title","overview":"Overview of $title","release_date":"1999-10-15",""" +
            """"vote_average":8.4,"vote_count":100,"poster_path":"/poster-$id.jpg","backdrop_path":null}"""

    private fun detailsJson(id: Int, title: String): String =
        movieJson(id, title).removeSuffix("}") +
            ""","runtime":139,"genres":[{"id":18,"name":"Drama"}],"tagline":"","videos":{"results":[""" +
            """{"name":"Official Trailer","site":"YouTube","key":"trailer-$id","type":"Trailer","official":true}]}}"""

    private companion object {
        val CATEGORIES = setOf("now_playing", "upcoming", "top_rated")
        const val NOT_FOUND_JSON =
            """{"success":false,"status_code":34,"status_message":"The resource you requested could not be found."}"""
    }
}

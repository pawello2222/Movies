package com.tersacore.movies.movies.tmdb

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.http.HttpTimeoutException
import java.time.Duration
import org.springframework.http.HttpRequest
import org.springframework.http.client.ClientHttpRequestExecution
import org.springframework.http.client.ClientHttpRequestInterceptor
import org.springframework.http.client.ClientHttpResponse

/**
 * Reports a response body that didn't arrive within the read timeout as an [HttpTimeoutException].
 *
 * Spring's JDK client enforces the read timeout on the body by closing the stream when it expires, so the read then
 * fails with a plain `IOException: closed` that looks like any other broken connection (and would become 502
 * instead of 504). This interceptor starts the same clock just before the request and, when a body read fails after
 * the deadline, rethrows the failure as a timeout, keeping the original as its cause.
 */
class BodyReadTimeoutInterceptor(private val readTimeout: Duration) : ClientHttpRequestInterceptor {

    override fun intercept(
        request: HttpRequest,
        body: ByteArray,
        execution: ClientHttpRequestExecution,
    ): ClientHttpResponse {
        val deadline = System.nanoTime() + readTimeout.toNanos()
        return DeadlineAwareResponse(execution.execute(request, body), deadline, readTimeout)
    }

    private class DeadlineAwareResponse(
        private val delegate: ClientHttpResponse,
        private val deadline: Long,
        private val readTimeout: Duration,
    ) : ClientHttpResponse by delegate {

        private val deadlineAwareBody: InputStream by lazy { DeadlineAwareInputStream(delegate.body) }

        override fun getBody(): InputStream = deadlineAwareBody

        private inner class DeadlineAwareInputStream(stream: InputStream) : FilterInputStream(stream) {

            override fun read(): Int = timed { super.read() }

            override fun read(b: ByteArray, off: Int, len: Int): Int = timed { super.read(b, off, len) }

            private inline fun <T> timed(read: () -> T): T = try {
                read()
            } catch (ex: IOException) {
                if (ex is HttpTimeoutException || System.nanoTime() - deadline < 0) throw ex
                throw HttpTimeoutException("Response body not received within $readTimeout").apply { initCause(ex) }
            }
        }
    }
}

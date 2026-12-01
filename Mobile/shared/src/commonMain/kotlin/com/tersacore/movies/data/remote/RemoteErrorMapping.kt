package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.ContentConvertException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/** Runs [block], translating every failure into [DataException]. Cancellation propagates. */
internal suspend fun <T> safeApiCall(block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: DataException) {
    throw e
} catch (e: HttpRequestTimeoutException) {
    throw DataException(DataError.Timeout, e)
} catch (e: ConnectTimeoutException) {
    throw DataException(DataError.Timeout, e)
} catch (e: SocketTimeoutException) {
    throw DataException(DataError.Timeout, e)
} catch (e: SerializationException) {
    throw DataException(DataError.Serialization, e)
} catch (e: ContentConvertException) {
    throw DataException(DataError.Serialization, e)
} catch (e: NoTransformationFoundException) {
    // A 2xx response that is not JSON, e.g. an HTML page from a misconfigured host.
    throw DataException(DataError.Serialization, e)
} catch (e: IOException) {
    throw DataException(DataError.Network, e)
} catch (e: Exception) {
    // Anything else (e.g. a malformed base URL, a closed engine) must still surface as a typed error, never escape
    // a coroutine: on Kotlin/Native an uncaught exception terminates the app.
    throw DataException(DataError.Unknown(e.message), e)
}

/** Throws a [DataException] for any non-2xx response. */
internal fun HttpResponse.requireSuccess(): HttpResponse {
    if (status.value in 200..299) return this
    throw DataException(status.toDataError())
}

internal fun HttpStatusCode.toDataError(): DataError = when (value) {
    401, 403 -> DataError.Unauthorized
    404 -> DataError.NotFound
    in 500..599 -> DataError.Server(value)
    else -> DataError.Client(value)
}

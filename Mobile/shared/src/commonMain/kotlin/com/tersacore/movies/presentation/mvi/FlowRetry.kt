package com.tersacore.movies.presentation.mvi

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.service.ErrorReporter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen

/**
 * Keeps observing after a failure: each failure is reported, passed to [onFailure] as a [DataError], and followed by
 * a re-subscription after a back-off that doubles from [initialDelayMillis] up to [maxDelayMillis]. The flow only
 * ends when its collector is cancelled.
 */
internal fun <T> Flow<T>.resubscribingOnFailure(
    operation: String,
    errorReporter: ErrorReporter,
    initialDelayMillis: Long = 1_000,
    maxDelayMillis: Long = 30_000,
    onFailure: suspend (DataError) -> Unit = {},
): Flow<T> = retryWhen { cause, attempt ->
    val error = (cause as? DataException)?.error ?: DataError.Unknown(cause.message)
    errorReporter.report(operation, error, cause)
    onFailure(error)
    delay((initialDelayMillis shl attempt.coerceAtMost(MAX_SHIFT).toInt()).coerceAtMost(maxDelayMillis))
    true
}

private const val MAX_SHIFT = 10L

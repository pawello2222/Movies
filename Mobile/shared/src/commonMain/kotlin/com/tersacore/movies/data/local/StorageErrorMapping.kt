package com.tersacore.movies.data.local

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Runs database work on [dispatcher], translating any failure into [DataError.Storage]. Cancellation propagates. */
internal suspend fun <T> safeStorageCall(dispatcher: CoroutineDispatcher, block: () -> T): T = withContext(dispatcher) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw DataException(DataError.Storage, e)
    }
}

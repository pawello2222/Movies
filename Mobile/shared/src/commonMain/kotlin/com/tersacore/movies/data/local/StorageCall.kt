package com.tersacore.movies.data.local

import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Runs database work on [dispatcher], translating any failure into [DataError.Storage]. Cancellation propagates. */
internal suspend fun <T> storageCall(dispatcher: CoroutineDispatcher, block: () -> T): T = withContext(dispatcher) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw DataException(DataError.Storage, e)
    }
}

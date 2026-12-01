package com.tersacore.movies.data.local

import com.tersacore.movies.data.local.db.MoviesDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.uuid.Uuid

/** The anonymous per-install identity used for the backend's favorites. Created once, then stable. */
internal class UserIdStore(
    private val database: MoviesDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun userId(): String = withContext(ioDispatcher) {
        database.transactionWithResult {
            database.appMetaQueries.insertIfAbsent(KEY, Uuid.random().toString())
            database.appMetaQueries.selectValue(KEY).executeAsOne()
        }
    }

    private companion object {
        const val KEY = "user_id"
    }
}

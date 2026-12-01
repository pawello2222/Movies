package com.tersacore.movies.data.local

import com.tersacore.movies.data.local.db.MoviesDatabase
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher

/** The anonymous per-install identity used for the backend's favorites. Created once, then stable. */
internal class InstallationIdLocalDataSource(
    private val database: MoviesDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun userId(): String = safeStorageCall(ioDispatcher) {
        val queries = database.appMetaQueries
        queries.selectValue(KEY).executeAsOneOrNull() ?: database.transactionWithResult {
            queries.insertIfAbsent(KEY, Uuid.random().toString())
            queries.selectValue(KEY).executeAsOne()
        }
    }

    private companion object {
        const val KEY = "user_id"
    }
}

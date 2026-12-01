package com.tersacore.movies.support

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import app.cash.sqldelight.driver.native.wrapConnection
import co.touchlab.sqliter.DatabaseConfiguration
import com.tersacore.movies.data.local.db.MoviesDatabase
import kotlin.uuid.Uuid

actual fun createTestDriver(): SqlDriver {
    val schema = MoviesDatabase.Schema
    return NativeSqliteDriver(
        DatabaseConfiguration(
            name = "test-${Uuid.random()}.db",
            version = schema.version.toInt(),
            inMemory = true,
            create = { connection -> wrapConnection(connection) { schema.create(it) } },
            upgrade = { _, _, _ -> },
        ),
    )
}

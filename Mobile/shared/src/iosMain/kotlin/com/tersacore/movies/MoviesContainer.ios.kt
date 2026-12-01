package com.tersacore.movies

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.domain.service.ErrorReporter
import com.tersacore.movies.platform.AppConfig
import io.ktor.client.engine.darwin.Darwin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/**
 * Builds the production container for iOS: Darwin (URLSession) networking and an on-disk SQLite database.
 * [errorReporter] receives failures the app handles silently, for logging.
 */
fun createMoviesContainer(config: AppConfig, errorReporter: ErrorReporter): MoviesContainer = MoviesContainer.create(
    config = config,
    engineFactory = { Darwin.create() },
    driver = NativeSqliteDriver(MoviesDatabase.Schema, "movies.db"),
    errorReporter = errorReporter,
    mainDispatcher = Dispatchers.Main,
    ioDispatcher = Dispatchers.IO,
)

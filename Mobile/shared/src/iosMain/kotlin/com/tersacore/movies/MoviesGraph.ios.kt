package com.tersacore.movies

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.platform.AppConfig
import io.ktor.client.engine.darwin.Darwin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/** Builds the production graph for iOS: Darwin (URLSession) networking and an on-disk SQLite database. */
fun createMoviesGraph(config: AppConfig): MoviesGraph = MoviesGraph.create(
    config = config,
    engineFactory = { Darwin.create() },
    driver = NativeSqliteDriver(MoviesDatabase.Schema, "movies.db"),
    mainDispatcher = Dispatchers.Main,
    ioDispatcher = Dispatchers.IO,
)

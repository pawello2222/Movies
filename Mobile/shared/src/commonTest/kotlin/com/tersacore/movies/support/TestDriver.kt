package com.tersacore.movies.support

import app.cash.sqldelight.db.SqlDriver

/** A fresh, empty in-memory database with the schema applied. */
expect fun createTestDriver(): SqlDriver

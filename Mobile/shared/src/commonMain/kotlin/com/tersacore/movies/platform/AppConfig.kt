package com.tersacore.movies.platform

/** Runtime configuration supplied by the host app. A `null` or blank value disables that data source. */
data class AppConfig(val backendBaseUrl: String?, val tmdbAccessToken: String?, val language: String = "en-US")

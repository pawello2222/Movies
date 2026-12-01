package com.tersacore.movies.domain.model

/** A YouTube trailer. Only created through [of], which rejects keys that aren't plain YouTube video ids. */
@ConsistentCopyVisibility
data class Trailer private constructor(val name: String, val youtubeKey: String) {
    val watchUrl: String get() = "https://www.youtube.com/watch?v=$youtubeKey"
    val embedUrl: String get() = "https://www.youtube-nocookie.com/embed/$youtubeKey?playsinline=1&autoplay=1"

    companion object {
        private val youtubeKeyPattern = Regex("^[A-Za-z0-9_-]{6,32}$")

        /** A trailer for a YouTube [key], or `null` when the key could break out of a URL. */
        fun of(name: String, key: String): Trailer? =
            key.takeIf { youtubeKeyPattern.matches(it) }?.let { Trailer(name, it) }
    }
}

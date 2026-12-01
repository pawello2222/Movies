package com.tersacore.movies.movies

import com.fasterxml.jackson.annotation.JsonValue
import org.springframework.core.convert.converter.Converter
import org.springframework.stereotype.Component

/** A TMDB movie list. [apiValue] is the value used in the API and by TMDB. */
enum class MovieCategory(@get:JsonValue val apiValue: String) {
    NOW_PLAYING("now_playing"),
    UPCOMING("upcoming"),
    TOP_RATED("top_rated"),
    ;

    override fun toString(): String = apiValue

    companion object {
        /** Parses [value] case-insensitively, so `now_playing` and `NOW_PLAYING` both work. */
        fun fromApiValue(value: String): MovieCategory =
            entries.firstOrNull { it.apiValue.equals(value.trim(), ignoreCase = true) }
                ?: throw IllegalArgumentException("Unknown movie category '$value'")
    }
}

/** Binds the `category` query parameter to [MovieCategory]. */
@Component
class MovieCategoryConverter : Converter<String, MovieCategory> {
    override fun convert(source: String): MovieCategory = MovieCategory.fromApiValue(source)
}

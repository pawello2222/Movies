package com.tersacore.movies.movies

import com.tersacore.movies.common.InvalidValueMessage
import java.util.Locale
import org.springframework.core.convert.converter.Converter
import org.springframework.stereotype.Component

/**
 * A TMDB language tag in canonical form: an ISO 639-1 language, optionally followed by an ISO 3166-1 region,
 * such as `en` or `en-US`.
 *
 * Catalog responses are cached per language, so the tag is normalised (lowercase language, uppercase region) and
 * only real ISO codes are accepted. Anything else is rejected with 400 instead of being forwarded to TMDB, which
 * keeps the number of cache keys bounded and stops junk values from spending the TMDB quota.
 */
@InvalidValueMessage(LANGUAGE_MESSAGE)
@ConsistentCopyVisibility
data class Language private constructor(val tag: String) {

    /** The language without its region, such as `en` for `en-US`. */
    val code: String
        get() = tag.substringBefore('-')

    override fun toString(): String = tag

    companion object {
        /** Language used when the client doesn't ask for one, and for favorite snapshots. */
        val DEFAULT = Language(DEFAULT_LANGUAGE)

        private val format = Regex(LANGUAGE_PATTERN)
        private val isoLanguages: Set<String> = Locale.getISOLanguages().toSet()
        private val isoRegions: Set<String> = Locale.getISOCountries().toSet()

        /** Parses [value] case-insensitively, or returns null when it isn't a known language (and region). */
        fun parse(value: String): Language? {
            val match = format.matchEntire(value.trim()) ?: return null
            val language = match.groupValues[1].lowercase(Locale.ROOT)
            val region = match.groupValues[2].uppercase(Locale.ROOT)
            return when {
                language !in isoLanguages -> null
                region.isEmpty() -> Language(language)
                region in isoRegions -> Language("$language-$region")
                else -> null
            }
        }

        fun of(value: String): Language = requireNotNull(parse(value)) { "Unknown language '$value'" }
    }
}

/** The default `language` request parameter. */
const val DEFAULT_LANGUAGE = "en-US"

/** Shape of an accepted `language` parameter, matched case-insensitively. */
const val LANGUAGE_PATTERN = "^([A-Za-z]{2})(?:-([A-Za-z]{2}))?$"

/** Validation message for an invalid `language` parameter. */
const val LANGUAGE_MESSAGE = "must be an ISO 639-1 language, optionally with an ISO 3166-1 region, such as en or en-US"

/** Binds the `language` query parameter to [Language]; unknown values become a 400 problem. */
@Component
class LanguageConverter : Converter<String, Language> {
    override fun convert(source: String): Language = Language.of(source)
}

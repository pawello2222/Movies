package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.service.Clock

/**
 * The cache-freshness rule (stale-while-revalidate): a cached listing younger than [maxAgeMillis] is shown without
 * asking the network; an older or missing one is refreshed.
 */
internal class CheckListingFreshnessUseCase(
    private val clock: Clock,
    private val maxAgeMillis: Long = DEFAULT_MAX_AGE_MILLIS,
) {
    /** Whether [listing] is fresh enough to skip a refresh. */
    operator fun invoke(listing: CachedListing?): Boolean =
        listing != null && clock.nowEpochMillis() - listing.fetchedAtEpochMillis < maxAgeMillis

    companion object {
        const val DEFAULT_MAX_AGE_MILLIS: Long = 60 * 60 * 1000
    }
}

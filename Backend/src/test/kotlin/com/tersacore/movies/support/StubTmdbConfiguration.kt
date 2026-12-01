package com.tersacore.movies.support

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.test.context.DynamicPropertyRegistrar

/** Starts a [StubTmdbServer] with the application context and points `tmdb.base-url` at it. */
@TestConfiguration(proxyBeanMethods = false)
class StubTmdbConfiguration {

    @Bean
    fun stubTmdbServer(): StubTmdbServer = StubTmdbServer(
        // 13 is only looked up by the TMDB outage test, so it is never cached before TMDB fails.
        mapOf(550 to "Fight Club", 680 to "Pulp Fiction", 13 to "Forrest Gump"),
    )

    @Bean
    fun stubTmdbProperties(server: StubTmdbServer): DynamicPropertyRegistrar =
        DynamicPropertyRegistrar { registry -> registry.add("tmdb.base-url", server::baseUrl) }
}

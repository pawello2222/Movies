package com.tersacore.movies.support

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.test.context.DynamicPropertyRegistrar

/** Starts a [StubTmdbServer] with the application context and points `tmdb.base-url` at it. */
@TestConfiguration(proxyBeanMethods = false)
class StubTmdbConfiguration {

    @Bean
    fun stubTmdbServer(): StubTmdbServer = StubTmdbServer(mapOf(550 to "Fight Club", 680 to "Pulp Fiction"))

    @Bean
    fun stubTmdbProperties(server: StubTmdbServer): DynamicPropertyRegistrar =
        DynamicPropertyRegistrar { registry -> registry.add("tmdb.base-url", server::baseUrl) }
}

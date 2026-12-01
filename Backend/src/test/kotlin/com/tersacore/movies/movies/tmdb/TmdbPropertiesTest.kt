package com.tersacore.movies.movies.tmdb

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration
import org.springframework.context.annotation.Configuration

/** The README promises that the service refuses to start without a TMDB key and says why. */
class TmdbPropertiesTest {

    private val contextRunner = ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration::class.java))
        .withUserConfiguration(PropertiesConfiguration::class.java)
        .withPropertyValues(
            "tmdb.base-url=https://api.themoviedb.org/3",
            "tmdb.image-base-url=https://image.tmdb.org/t/p",
            "tmdb.connect-timeout=2s",
            "tmdb.read-timeout=5s",
        )

    @ParameterizedTest
    @ValueSource(strings = ["", "   "])
    fun `startup fails on a blank TMDB_API_KEY and names the variable`(apiKey: String) {
        contextRunner.withPropertyValues("tmdb.api-key=$apiKey").run { context ->
            assertThat(context).hasFailed()
            assertThat(context.startupFailure)
                .rootCause()
                .hasMessageContaining("tmdb")
                .hasMessageContaining("TMDB_API_KEY")
        }
    }

    @Test
    fun `starts with a key and never prints it`() {
        contextRunner.withPropertyValues("tmdb.api-key=$SECRET").run { context ->
            assertThat(context).hasNotFailed()
            assertThat(context.getBean(TmdbProperties::class.java).toString()).doesNotContain(SECRET)
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(TmdbProperties::class)
    class PropertiesConfiguration

    private companion object {
        const val SECRET = "s3cr3t-token"
    }
}

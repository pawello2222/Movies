package com.tersacore.movies.movies.tmdb

import com.tersacore.movies.movies.Language
import com.tersacore.movies.movies.tmdb.TmdbProperties
import com.tersacore.movies.support.StubTmdbServer
import java.time.Duration
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatExceptionOfType
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.http.HttpStatus

/**
 * Read timeouts through the production `tmdbRestClient` bean (JDK `HttpClient`) against a slow local server,
 * rather than a simulated exception.
 */
class TmdbTimeoutTest {

    @Test
    fun `a response whose headers arrive too late is a 504`() {
        StubTmdbServer(movies, headerDelay = SLOW).use { server ->
            assertGatewayTimeout(server)
        }
    }

    @Test
    fun `a response whose body arrives too late is a 504 too`() {
        StubTmdbServer(movies, bodyDelay = SLOW).use { server ->
            assertGatewayTimeout(server)
        }
    }

    @Test
    fun `a response within the read timeout is mapped normally`() {
        StubTmdbServer(movies).use { server ->
            contextRunner(server).run { context ->
                val details = context.getBean(TmdbClient::class.java).movieDetails(550, Language.DEFAULT)

                assertThat(details.summary.title).isEqualTo("Fight Club")
            }
        }
    }

    private fun assertGatewayTimeout(server: StubTmdbServer) {
        contextRunner(server).run { context ->
            val client = context.getBean(TmdbClient::class.java)

            assertThatExceptionOfType(TmdbTimeoutException::class.java)
                .isThrownBy { client.movieDetails(550, Language.DEFAULT) }
                .satisfies({ assertThat(it.statusCode).isEqualTo(HttpStatus.GATEWAY_TIMEOUT) })
        }
    }

    private fun contextRunner(server: StubTmdbServer) = ApplicationContextRunner()
        .withConfiguration(
            AutoConfigurations.of(
                JacksonAutoConfiguration::class.java,
                HttpMessageConvertersAutoConfiguration::class.java,
                RestClientAutoConfiguration::class.java,
            ),
        )
        .withUserConfiguration(TmdbClientConfiguration::class.java)
        .withPropertyValues(
            "tmdb.api-key=test-token",
            "tmdb.base-url=${server.baseUrl}",
            "tmdb.image-base-url=https://image.tmdb.test/t/p",
            "tmdb.connect-timeout=1s",
            "tmdb.read-timeout=$READ_TIMEOUT",
        )

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(TmdbProperties::class)
    @Import(TmdbConfig::class, TmdbClient::class)
    class TmdbClientConfiguration

    private companion object {
        const val READ_TIMEOUT = "300ms"
        val SLOW: Duration = Duration.ofSeconds(2)
        val movies = mapOf(550 to "Fight Club")
    }
}

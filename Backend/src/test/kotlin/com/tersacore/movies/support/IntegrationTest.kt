package com.tersacore.movies.support

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.assertj.MockMvcTester

/** Full application on Testcontainers PostgreSQL with TMDB stubbed. Subclasses share one cached context. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class, StubTmdbConfiguration::class)
abstract class IntegrationTest {

    @Autowired
    protected lateinit var mvc: MockMvcTester

    @Autowired
    protected lateinit var tmdb: StubTmdbServer
}

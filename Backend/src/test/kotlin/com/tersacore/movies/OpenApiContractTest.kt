package com.tersacore.movies

import com.tersacore.movies.support.IntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * Fails when the API contract generated from the code differs from the committed `openapi/openapi.yaml`.
 *
 * After an intended API change, regenerate the file with `./gradlew test --tests '*OpenApiContractTest' -PupdateOpenApi`
 * and commit it.
 */
class OpenApiContractTest : IntegrationTest() {

    private val contract = Path.of("openapi", "openapi.yaml")

    @Test
    fun `committed OpenAPI contract matches the generated one`() {
        val generated = mvc.get().uri("/v3/api-docs.yaml").exchange().response
            .getContentAsString(Charsets.UTF_8)
            .normalized()

        if (System.getProperty("openapi.update").toBoolean()) {
            Files.writeString(contract, generated)
        }

        assertThat(Files.readString(contract).normalized())
            .withFailMessage {
                "openapi/openapi.yaml is out of date. Regenerate it with " +
                    "./gradlew test --tests '*OpenApiContractTest' -PupdateOpenApi and commit the result."
            }
            .isEqualTo(generated)
    }

    private fun String.normalized(): String = replace("\r\n", "\n").trimEnd() + "\n"
}

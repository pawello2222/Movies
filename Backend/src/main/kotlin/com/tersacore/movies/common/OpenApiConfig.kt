package com.tersacore.movies.common

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.examples.Example
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.info.License
import io.swagger.v3.oas.models.media.ArraySchema
import io.swagger.v3.oas.models.media.Content
import io.swagger.v3.oas.models.media.IntegerSchema
import io.swagger.v3.oas.models.media.MediaType
import io.swagger.v3.oas.models.media.ObjectSchema
import io.swagger.v3.oas.models.media.Schema
import io.swagger.v3.oas.models.media.StringSchema
import io.swagger.v3.oas.models.responses.ApiResponse
import io.swagger.v3.oas.models.servers.Server
import io.swagger.v3.oas.models.tags.Tag
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * API metadata plus the shared problem schema and error responses that operations reference
 * (for example `@ApiResponse(responseCode = "404", ref = OpenApiConfig.MOVIE_NOT_FOUND)`).
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    @Bean
    fun moviesOpenApi(): OpenAPI =
        OpenAPI()
            .info(
                Info()
                    .title("Movies API")
                    .version("v1")
                    .description(API_DESCRIPTION)
                    .license(License().name("Movie data from TMDB").url("https://www.themoviedb.org")),
            )
            .servers(listOf(Server().url("http://localhost:8080").description("Local (Docker Compose)")))
            .tags(
                listOf(
                    Tag().name(MOVIES_TAG).description("Movie catalog, proxied from TMDB and cached."),
                    Tag().name(FAVORITES_TAG).description("A user's favorite movies, stored in PostgreSQL."),
                ),
            )
            .components(
                Components()
                    .addSchemas(FIELD_VIOLATION_SCHEMA, fieldViolationSchema())
                    .addSchemas(PROBLEM_SCHEMA, problemSchema())
                    .addResponses(
                        "BadRequest",
                        problemResponse(
                            "Invalid input. `errors` lists each invalid field or parameter.",
                            problemExample(
                                status = 400,
                                title = "Bad Request",
                                detail = "One or more values are invalid.",
                                instance = "/api/v1/movies",
                                errors = listOf(
                                    mapOf("field" to "category", "message" to "must be one of: now_playing, upcoming, top_rated"),
                                ),
                            ),
                        ),
                    )
                    .addResponses(
                        "MovieNotFound",
                        problemResponse(
                            "TMDB has no movie with this id.",
                            problemExample(404, "Not Found", "No movie exists with id 999999999.", "/api/v1/movies/999999999"),
                        ),
                    )
                    .addResponses(
                        "FavoriteNotFound",
                        problemResponse(
                            "The movie is not a favorite of this user.",
                            problemExample(
                                404,
                                "Not Found",
                                "Movie 550 is not a favorite of user $EXAMPLE_USER_ID.",
                                "/api/v1/users/$EXAMPLE_USER_ID/favorites/550",
                            ),
                        ),
                    )
                    .addResponses(
                        "FavoriteConflict",
                        problemResponse(
                            "The movie is already a favorite of this user.",
                            problemExample(
                                409,
                                "Conflict",
                                "Movie 550 is already a favorite of user $EXAMPLE_USER_ID.",
                                "/api/v1/users/$EXAMPLE_USER_ID/favorites",
                            ),
                        ),
                    )
                    .addResponses(
                        "BadGateway",
                        problemResponse(
                            "TMDB failed or rejected the request (for example because of an invalid API key).",
                            problemExample(502, "Bad Gateway", "The movie catalog (TMDB) is currently unavailable.", "/api/v1/movies/550"),
                        ),
                    )
                    .addResponses(
                        "GatewayTimeout",
                        problemResponse(
                            "TMDB did not respond in time.",
                            problemExample(504, "Gateway Timeout", "The movie catalog (TMDB) did not respond in time.", "/api/v1/movies/550"),
                        ),
                    ),
            )

    private fun fieldViolationSchema(): Schema<*> =
        ObjectSchema()
            .description("A single invalid field or parameter.")
            .addProperty("field", StringSchema().description("Name of the invalid body field or request parameter.").example("movieId"))
            .addProperty("message", StringSchema().description("Why the value was rejected.").example("must be greater than 0"))
            .required(listOf("field", "message"))

    private fun problemSchema(): Schema<*> =
        ObjectSchema()
            .description("An RFC 9457 problem. Every error response uses this shape with `application/problem+json`.")
            .addProperty(
                "type",
                StringSchema().format("uri").description("Problem type URI. This API omits it, which means `about:blank`."),
            )
            .addProperty("title", StringSchema().description("HTTP status phrase.").example("Not Found"))
            .addProperty("status", IntegerSchema().description("HTTP status code.").example(404))
            .addProperty("detail", StringSchema().description("Human-readable explanation.").example("No movie exists with id 999999999."))
            .addProperty("instance", StringSchema().format("uri-reference").description("Request path.").example("/api/v1/movies/999999999"))
            .addProperty(
                ERRORS_PROPERTY,
                ArraySchema()
                    .description("Invalid fields or parameters; present on 400 responses.")
                    .items(Schema<Any>().`$ref`(FIELD_VIOLATION_SCHEMA)),
            )
            .required(listOf("title", "status", "detail", "instance"))

    private fun problemResponse(description: String, example: Map<String, Any>): ApiResponse =
        ApiResponse()
            .description(description)
            .content(
                Content().addMediaType(
                    PROBLEM_JSON,
                    MediaType()
                        .schema(Schema<Any>().`$ref`(PROBLEM_SCHEMA))
                        .addExamples("problem", Example().value(example)),
                ),
            )

    private fun problemExample(
        status: Int,
        title: String,
        detail: String,
        instance: String,
        errors: List<Map<String, String>>? = null,
    ): Map<String, Any> =
        buildMap {
            put("title", title)
            put("status", status)
            put("detail", detail)
            put("instance", instance)
            errors?.let { put(ERRORS_PROPERTY, it) }
        }

    companion object {
        const val MOVIES_TAG = "Movies"
        const val FAVORITES_TAG = "Favorites"

        const val BAD_REQUEST = "#/components/responses/BadRequest"
        const val MOVIE_NOT_FOUND = "#/components/responses/MovieNotFound"
        const val FAVORITE_NOT_FOUND = "#/components/responses/FavoriteNotFound"
        const val FAVORITE_CONFLICT = "#/components/responses/FavoriteConflict"
        const val BAD_GATEWAY = "#/components/responses/BadGateway"
        const val GATEWAY_TIMEOUT = "#/components/responses/GatewayTimeout"

        private const val PROBLEM_SCHEMA = "Problem"
        private const val FIELD_VIOLATION_SCHEMA = "FieldViolation"
        private const val PROBLEM_JSON = "application/problem+json"
        private const val EXAMPLE_USER_ID = "3f0c2a8e-6a4e-4f7b-9a59-0c1d2e3f4a5b"

        private val API_DESCRIPTION =
            """
            Backend of the Movies app: browse TMDB movie categories, read movie details with trailers,
            and keep per-user favorites.

            * Every error is an [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem (`application/problem+json`).
            * Users are anonymous: the app creates a UUID on first launch and uses it in favorites paths. There is no authentication.
            * Movie lists are cached for 10 minutes and movie details for 1 hour.
            """.trimIndent()
    }
}

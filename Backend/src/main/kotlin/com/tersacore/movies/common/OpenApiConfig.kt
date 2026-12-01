package com.tersacore.movies.common

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.examples.Example
import io.swagger.v3.oas.models.headers.Header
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
import org.springdoc.core.customizers.OpenApiCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * API metadata plus the shared problem schema and error responses that operations reference
 * (for example `@ApiResponse(responseCode = "404", ref = OpenApiConfig.MOVIE_NOT_FOUND)`).
 *
 * Errors that any operation can produce are added by [commonProblemResponses] rather than repeated on each one:
 * 406 and 500 everywhere, and 415 on operations with a request body.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    @Bean
    fun moviesOpenApi(): OpenAPI = OpenAPI()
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
                                mapOf(
                                    "field" to "category",
                                    "message" to "must be one of: now_playing, upcoming, top_rated",
                                ),
                            ),
                        ),
                    ),
                )
                .addResponses(
                    "MovieNotFound",
                    problemResponse(
                        "TMDB has no movie with this id.",
                        problemExample(
                            404,
                            "Not Found",
                            "No movie exists with id 999999999.",
                            "/api/v1/movies/999999999",
                        ),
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
                    "MethodNotAllowed",
                    problemResponse(
                        "The path exists but doesn't support this HTTP method. `Allow` lists the supported ones.",
                        problemExample(
                            405,
                            "Method Not Allowed",
                            "Method 'PUT' is not supported.",
                            "/api/v1/movies",
                        ),
                    ).addHeaderObject(
                        "Allow",
                        Header().description("Supported methods.").schema(StringSchema().example("GET")),
                    ),
                )
                .addResponses(
                    "NotAcceptable",
                    problemResponse(
                        "The `Accept` header allows neither `application/json` nor `application/problem+json`.",
                        problemExample(
                            406,
                            "Not Acceptable",
                            "Acceptable representations: [application/json, application/*+json, application/yaml].",
                            "/api/v1/movies",
                        ),
                    ),
                )
                .addResponses(
                    "UnsupportedMediaType",
                    problemResponse(
                        "The request body is not `application/json`.",
                        problemExample(
                            415,
                            "Unsupported Media Type",
                            "Content-Type 'text/plain' is not supported.",
                            "/api/v1/users/$EXAMPLE_USER_ID/favorites",
                        ),
                    ),
                )
                .addResponses(
                    "InternalServerError",
                    problemResponse(
                        "An unexpected error. Details are logged on the server, not returned.",
                        problemExample(
                            500,
                            "Internal Server Error",
                            "An unexpected error occurred.",
                            "/api/v1/movies",
                        ),
                    ),
                )
                .addResponses(
                    "BadGateway",
                    problemResponse(
                        "TMDB failed or rejected the request (for example because of an invalid API key).",
                        problemExample(
                            502,
                            "Bad Gateway",
                            "The movie catalog (TMDB) is currently unavailable.",
                            "/api/v1/movies/550",
                        ),
                    ),
                )
                .addResponses(
                    "ServiceUnavailable",
                    problemResponse(
                        "TMDB is rate limiting this service. Retry after the `Retry-After` delay when present.",
                        problemExample(
                            503,
                            "Service Unavailable",
                            "The movie catalog (TMDB) is receiving too many requests. Try again later.",
                            "/api/v1/movies/550",
                        ),
                    ).addHeaderObject(
                        "Retry-After",
                        Header()
                            .description("TMDB's `Retry-After`: seconds to wait, or an HTTP date. Optional.")
                            .schema(StringSchema().example("10")),
                    ),
                )
                .addResponses(
                    "GatewayTimeout",
                    problemResponse(
                        "TMDB did not respond in time.",
                        problemExample(
                            504,
                            "Gateway Timeout",
                            "The movie catalog (TMDB) did not respond in time.",
                            "/api/v1/movies/550",
                        ),
                    ),
                ),
        )

    /** Adds the problems that every operation (406, 500) or every operation with a body (415) can answer. */
    @Bean
    fun commonProblemResponses(): OpenApiCustomizer = OpenApiCustomizer { openApi ->
        openApi.paths.orEmpty().values
            .flatMap { it.readOperations() }
            .forEach { operation ->
                operation.responses
                    .addApiResponse("406", ApiResponse().`$ref`(NOT_ACCEPTABLE))
                    .addApiResponse("500", ApiResponse().`$ref`(INTERNAL_SERVER_ERROR))
                if (operation.requestBody != null) {
                    operation.responses.addApiResponse("415", ApiResponse().`$ref`(UNSUPPORTED_MEDIA_TYPE))
                }
            }
    }

    /**
     * Required request body properties are never `null` in the contract. Some are nullable in Kotlin only so that
     * Bean Validation can report a missing value as "is required", which springdoc would otherwise document as
     * `type: [integer, "null"]`.
     */
    @Bean
    fun nonNullRequiredRequestProperties(): OpenApiCustomizer = OpenApiCustomizer { openApi ->
        val schemas = openApi.components?.schemas.orEmpty()
        openApi.paths.orEmpty().values
            .flatMap { it.readOperations() }
            .flatMap { it.requestBody?.content?.values.orEmpty() }
            .mapNotNull { media -> media.schema?.`$ref`?.substringAfterLast('/')?.let(schemas::get) }
            .forEach { schema ->
                schema.required.orEmpty().forEach { name ->
                    schema.properties?.get(name)?.let { property -> property.types = property.types?.minus("null") }
                }
            }
    }

    private fun fieldViolationSchema(): Schema<*> = ObjectSchema()
        .description("A single invalid field or parameter.")
        .addProperty(
            "field",
            StringSchema().description("Name of the invalid body field or request parameter.").example("movieId"),
        )
        .addProperty(
            "message",
            StringSchema().description("Why the value was rejected.").example("must be greater than 0"),
        )
        .required(listOf("field", "message"))

    private fun problemSchema(): Schema<*> = ObjectSchema()
        .description("An RFC 9457 problem. Every error response uses this shape with `application/problem+json`.")
        .addProperty(
            "type",
            StringSchema().format(
                "uri",
            ).description("Problem type URI. This API omits it, which means `about:blank`."),
        )
        .addProperty("title", StringSchema().description("HTTP status phrase.").example("Not Found"))
        .addProperty("status", IntegerSchema().description("HTTP status code.").example(404))
        .addProperty(
            "detail",
            StringSchema().description("Human-readable explanation.").example("No movie exists with id 999999999."),
        )
        .addProperty(
            "instance",
            StringSchema().format("uri-reference").description("Request path.").example("/api/v1/movies/999999999"),
        )
        .addProperty(
            ERRORS_PROPERTY,
            ArraySchema()
                .description("Invalid fields or parameters; present on 400 responses.")
                .items(Schema<Any>().`$ref`(FIELD_VIOLATION_SCHEMA)),
        )
        .required(listOf("title", "status", "detail", "instance"))

    private fun problemResponse(description: String, example: Map<String, Any>): ApiResponse = ApiResponse()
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
    ): Map<String, Any> = buildMap {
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
        const val SERVICE_UNAVAILABLE = "#/components/responses/ServiceUnavailable"
        const val GATEWAY_TIMEOUT = "#/components/responses/GatewayTimeout"

        private const val NOT_ACCEPTABLE = "#/components/responses/NotAcceptable"
        private const val UNSUPPORTED_MEDIA_TYPE = "#/components/responses/UnsupportedMediaType"
        private const val INTERNAL_SERVER_ERROR = "#/components/responses/InternalServerError"

        private const val PROBLEM_SCHEMA = "Problem"
        private const val FIELD_VIOLATION_SCHEMA = "FieldViolation"
        private const val PROBLEM_JSON = "application/problem+json"
        private const val EXAMPLE_USER_ID = "3f0c2a8e-6a4e-4f7b-9a59-0c1d2e3f4a5b"

        private val API_DESCRIPTION =
            """
            Backend of the Movies app: browse TMDB movie categories, read movie details with trailers,
            and keep per-user favorites.

            * Every error is an [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem (`application/problem+json`).
              Besides the responses listed per operation, any operation can answer 406 (unacceptable `Accept`) and
              500, operations with a body 415, and a known path called with an unsupported method answers 405
              (see the `MethodNotAllowed` response).
            * Users are anonymous: the app creates a UUID on first launch and uses it in favorites paths.
              There is no authentication.
            * Movie lists are cached for 10 minutes and movie details for 1 hour. Unknown movie ids are remembered
              for 10 minutes. TMDB rate limiting is answered with 503 and TMDB's `Retry-After`.
            """.trimIndent()
    }
}

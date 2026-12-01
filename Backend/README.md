# Movies — Backend

A small Spring Boot service (Kotlin) that proxies TMDB through its own DTOs and stores users' favorites in PostgreSQL.

> Work in progress (milestone M1). Planned sections:

## Run with Docker

Prerequisites, `.env` setup (`TMDB_API_KEY`), `docker compose up --build`, and how to check health.

## API documentation

Swagger UI at `http://localhost:8080/swagger-ui.html`, OpenAPI spec at `/v3/api-docs`, and the committed contract at [`openapi/openapi.yaml`](openapi/).

## Endpoints

A summary of `/api/v1` with status codes.

## Design decisions

Covers Spring Data JDBC, caching, error format (Problem Details), favorites semantics (201/409/204/404), and API versioning.

## Tests

Web-layer slices, persistence on Testcontainers PostgreSQL, the TMDB client, and the contract check.

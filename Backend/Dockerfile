# syntax=docker/dockerfile:1

# --- Build: compile the boot jar on JDK 25 and split it into layers -----------------------------
# eclipse-temurin:25-jdk
FROM eclipse-temurin@sha256:ce2ef9d2d67a68de5e196d4de9d743327c44a10b57fe02ec39f572c652cacfd3 AS build
WORKDIR /workspace

# The Gradle distribution and the dependency jars live in a BuildKit cache mount. It survives between builds but is
# never part of an image layer, so there is no separate dependency layer: rebuilds after a source change reuse the
# cache mount and download nothing again.
# Tests need Docker (Testcontainers), so they run outside the image build: ./gradlew build.
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY src src
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon bootJar \
    && java -Djarmode=tools -jar build/libs/movies-api.jar extract --layers --destination extracted

# --- Runtime: JRE 25, layered jar, non-root user -----------------------------------------------
# eclipse-temurin:25-jre
FROM eclipse-temurin@sha256:4ed132f6832e9804b123e89a849a7b4502756ae64a4ee08ebab939d9d5d0a9fa

# curl backs the health check, which is defined in compose.yaml.
RUN apt-get update \
    && apt-get install --yes --no-install-recommends curl \
    && apt-get clean \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system spring \
    && useradd --system --gid spring --no-create-home --shell /usr/sbin/nologin spring

WORKDIR /app
# Least to most frequently changing, so rebuilds after code changes only replace the last layer.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER spring:spring
EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "movies-api.jar"]

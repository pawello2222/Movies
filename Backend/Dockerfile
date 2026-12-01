# syntax=docker/dockerfile:1

# --- Build: compile the boot jar on JDK 25 and split it into layers -----------------------------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace

# Resolve Gradle and the dependencies first, so source changes reuse this layer.
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon --quiet dependencies > /dev/null

# Tests need Docker (Testcontainers), so they run outside the image build: ./gradlew build.
COPY src src
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon bootJar \
    && java -Djarmode=tools -jar build/libs/movies-api.jar extract --layers --destination extracted

# --- Runtime: JRE 25, layered jar, non-root user -----------------------------------------------
FROM eclipse-temurin:25-jre

# curl backs the health check.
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

HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=5 \
    CMD curl --fail --silent --show-error http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "movies-api.jar"]

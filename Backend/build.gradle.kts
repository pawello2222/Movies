import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.ktlint)
}

group = "com.tersacore"
version = "1.0.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_25
        javaParameters = true
        allWarningsAsErrors = true
        freeCompilerArgs.add("-Xjsr305=strict")
    }
}

// Formatting follows the repository's root .editorconfig (IntelliJ IDEA style, 120 columns). `check` runs ktlintCheck.
ktlint {
    version = libs.versions.ktlint.engine
}

val mockitoAgent: Configuration = configurations.create("mockitoAgent")

dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.data.jdbc)
    implementation(libs.spring.boot.starter.cache)
    implementation(libs.spring.boot.starter.restclient)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.caffeine)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.kotlin.reflect)
    implementation(libs.springdoc.openapi.starter.webmvc.ui)
    runtimeOnly(libs.postgresql)

    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.boot.starter.data.jdbc.test)
    testImplementation(libs.spring.boot.starter.restclient.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
    testRuntimeOnly(libs.junit.platform.launcher)

    mockitoAgent(platform(libs.spring.boot.bom))
    mockitoAgent(libs.mockito.core) { isTransitive = false }
}

tasks.jar {
    enabled = false
}

tasks.bootJar {
    archiveFileName = "movies-api.jar"
}

val updateOpenApi = providers.gradleProperty("updateOpenApi").isPresent

tasks.test {
    useJUnitPlatform()
    jvmArgs("-javaagent:${mockitoAgent.asPath}", "-Xshare:off")
    systemProperty("openapi.update", updateOpenApi.toString())
    inputs.file(layout.projectDirectory.file("openapi/openapi.yaml"))
        .withPropertyName("openApiContract")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    if (updateOpenApi) {
        outputs.upToDateWhen { false }
    }
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

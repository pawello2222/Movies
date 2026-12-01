plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.skie)
    alias(libs.plugins.ktlint)
}

kotlin {
    jvm()

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
            binaryOption("bundleId", "com.tersacore.movies.shared")
        }
    }

    compilerOptions {
        allWarningsAsErrors = true
        optIn.addAll("kotlin.time.ExperimentalTime", "kotlin.uuid.ExperimentalUuidApi")
    }

    sourceSets {
        matching { it.name.endsWith("Test") }.configureEach {
            languageSettings.optIn("kotlinx.coroutines.ExperimentalCoroutinesApi")
        }
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.sqldelight.coroutines)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.turbine)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native.driver)
        }
        jvmTest.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
    }
}

sqldelight {
    databases {
        create("MoviesDatabase") {
            packageName = "com.tersacore.movies.data.local.db"
            // Snapshots of every released schema version (`<version>.db`); `verifySqlDelightMigration` (part of
            // `check`) proves the `.sqm` migrations turn each into the current schema. After a schema change, add a
            // migration and run `generateCommonMainMoviesDatabaseSchema` to snapshot the new version.
            schemaOutputDirectory = file("src/commonMain/sqldelight/databases")
            verifyMigrations = true
        }
    }
}

ktlint {
    version = libs.versions.ktlintTool.get()
    filter {
        exclude { it.file.path.contains("/build/") }
    }
}

// The required test command (`jvmTest`) also proves the schema snapshots and migrations still match.
tasks.named("jvmTest") { dependsOn("verifySqlDelightMigration") }

// The backend (phase 5, ADR-0007): Ktor on the JVM with SQLite. It shares libs/chess with the app so moves are
// validated with the same rules. Runs in Docker; never part of apps/app.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.template.codequality)
    application
}

dependencies {
    implementation(projects.libs.chess)
    implementation(projects.libs.apiContract)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.cors)
    implementation(libs.ktor.server.forwarded.header)
    implementation(libs.ktor.server.rate.limit)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.sqldelight.sqlite.driver)
    implementation(libs.sqlite.jdbc)
    implementation(libs.logback.classic)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.content.negotiation)
    // End-to-end: the app's own client (libs/api-client) against this server.
    testImplementation(projects.libs.apiClient)
    testImplementation(projects.libs.logging)
    testImplementation(projects.libs.parental)
    testImplementation(projects.libs.storage)
}

sqldelight {
    databases {
        create("ServerDatabase") {
            packageName = "com.goda87.ajedrez.server.db"
            dialect("app.cash.sqldelight:sqlite-3-38-dialect:${libs.versions.sqldelight.get()}")
            // The schema is the sum of the migrations (1.sqm, 2.sqm…), checked at build time.
            srcDirs("src/main/sqldelight")
            deriveSchemaFromMigrations = true
            verifyMigrations = true
        }
    }
}

application {
    mainClass = "com.goda87.ajedrez.server.MainKt"
}

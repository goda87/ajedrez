// The backend (phase 5, ADR-0007): Ktor on the JVM with SQLite. The schema, the services and the rules live in
// :server:core, shared with the Cloudflare host (:server:workers, plan 05b); this module is the Ktor host for them.
// Runs in Docker; never part of apps/app.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.template.codequality)
    application
}

dependencies {
    implementation(projects.server.core)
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
    testImplementation(libs.ktor.client.cio)
    // End-to-end: the app's own client (libs/api-client) against this server.
    testImplementation(projects.libs.apiClient)
    testImplementation(projects.libs.logging)
    testImplementation(projects.libs.parental)
    testImplementation(projects.libs.storage)
}

application {
    mainClass = "com.goda87.ajedrez.server.MainKt"
}

/**
 * The same suite against :server:core's `ApiRouter`, the API the Cloudflare host (plan 05b) serves: both hosts are
 * held to one set of tests. Left out: the tests that mount Ktor-only routes to probe Ktor's plugins; core's own
 * tests (`ApiRouterTest`) cover those checks for the router.
 */
val routerTest by tasks.registering(Test::class) {
    description = "Runs the server tests through ApiRouter instead of the Ktor routes."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    systemProperty("ajedrez.host", "router")
    filter {
        listOf(
            "ownerOnlyRoutesRefuseEveryoneElse",
            "aClubIsInvisibleToWhoeverIsNotInIt",
            "errorsNeverShowInternals",
            "codeEntriesHaveTheirOwnStricterLimit",
            "checksFailClosedOutsideSignedIn",
            "nestedChecksAnswerOnce",
        ).forEach { excludeTestsMatching("*.ServerBaseTest.$it") }
    }
}

tasks.check { dependsOn(routerTest) }

/**
 * [RemoteContractTest] against a running server: `AJEDREZ_CONTRACT_URL` (e.g. `http://localhost:8787`, from
 * `npm run dev` in server/workers) and `AJEDREZ_CONTRACT_ADMIN_TOKEN`. CI runs it against `wrangler dev`.
 */
val contractTest by tasks.registering(Test::class) {
    description = "Plays the end-to-end scenario against the server at AJEDREZ_CONTRACT_URL."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    filter { includeTestsMatching("*.RemoteContractTest") }
    outputs.upToDateWhen { false }
}

// Bot calibration (plan 02, task 2.4): plays the bots against each other and against Stockfish's own strength
// limiter, then estimates their Elo. A developer tool: it never ships and is not part of apps/app.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.template.codequality)
    application
}

dependencies {
    implementation(projects.libs.engine)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.kotlin.test)
}

application {
    mainClass = "com.goda87.ajedrez.arena.MainKt"
}

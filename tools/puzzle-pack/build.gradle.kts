// Puzzle pack builder (plan 04): filters the Lichess puzzle database (CC0) down to a small pack for children,
// checked move by move with libs/chess. A developer tool: it never ships and is not part of apps/app.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.template.codequality)
    application
}

dependencies {
    implementation(projects.libs.chess)
    testImplementation(libs.kotlin.test)
}

application {
    mainClass = "com.goda87.ajedrez.puzzlepack.MainKt"
}

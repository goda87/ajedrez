import buildlogic.appIdentity
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.template.metro)
    alias(libs.plugins.template.codequality)
}

dependencies {
    implementation(projects.apps.app)
    implementation(compose.desktop.currentOs)
    implementation(libs.jetbrains.compose.runtime)
    implementation(libs.jetbrains.compose.ui)
    // Dispatchers.Main on the desktop is the Swing event thread.
    implementation(libs.kotlinx.coroutines.swing)
    // The HTTP engine is the shell's decision, never a library's.
    implementation(libs.ktor.client.cio)
}

compose.desktop {
    application {
        mainClass = "com.goda87.ajedrez.desktop.MainKt"

        nativeDistributions {
            val identity = appIdentity
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = identity.name
            // macOS requires MAJOR > 0.
            packageVersion = identity.versionName
            macOS { bundleID = identity.applicationId }
        }
    }
}

// `./gradlew :apps:desktop-app:run` is a development run: turn on debug logging.
// The compose plugin registers `run` late, hence `matching` rather than `named`.
tasks.withType<JavaExec>().matching { it.name == "run" }.configureEach {
    systemProperty("app.debug", "true")
}

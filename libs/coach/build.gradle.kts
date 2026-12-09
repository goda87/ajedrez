import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.metro)
}

// The coach: move classification, tactical motifs and kid-friendly explanations, on top of `ChessEngine`.
// No Compose and no Ktor: the review feature consumes it, and the server may one day too.
kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            api(projects.libs.engine)
            implementation(projects.libs.coroutines)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

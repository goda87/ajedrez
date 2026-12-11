import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.kmp.compose)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.template.metro)
    alias(libs.plugins.kotlin.serialization)
}

// Parental control (ADR-0008): the adult's PIN, the gate that asks for it, and "solo offline", closed by default.
kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.libs.coroutines)
            implementation(projects.libs.designsystem)
            implementation(projects.libs.logging)
            implementation(projects.libs.navigation)
            implementation(projects.libs.storage)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        jvmTest.dependencies {
            implementation(libs.jetbrains.compose.ui.test)
            implementation(compose.desktop.currentOs)
        }
    }
}

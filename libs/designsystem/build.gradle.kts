import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.kmp.compose)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            // Re-exported: every screen builds on Material 3 and its icons through the design system.
            api(libs.jetbrains.compose.material3)
            api(libs.jetbrains.compose.material.icons.core)
            api(libs.jetbrains.compose.components.resources)
        }
    }
}

// `common_*` strings are shared by every feature, so this module's `Res` is public (features' are internal).
compose.resources {
    publicResClass = true
}

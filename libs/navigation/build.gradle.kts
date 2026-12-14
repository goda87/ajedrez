import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.kmp.compose)
    // Only for `compose.desktop.currentOs` in the JVM UI tests: this module owns no resources.
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            // navigation3-runtime and lifecycle-viewmodel-navigation3 are multiplatform upstream; only
            // navigation3-ui (NavDisplay) comes from the JetBrains port.
            api(libs.androidx.navigation3.runtime)
            api(libs.androidx.lifecycle.viewmodel.navigation3)
            api(libs.androidx.savedstate)
            api(libs.jetbrains.navigation3.ui)
            api(libs.kotlinx.serialization.core)
            implementation(libs.kotlinx.coroutines.core)
        }
        androidMain.dependencies {
            // Pins the real AndroidX navigation3-ui on Android; the JetBrains alias would otherwise pull an
            // older one and split it from navigation3-runtime.
            api(libs.androidx.navigation3.ui)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.jetbrains.compose.ui.test)
            implementation(compose.desktop.currentOs)
        }
    }
}

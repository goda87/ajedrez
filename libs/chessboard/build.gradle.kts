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
            api(projects.libs.chess)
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

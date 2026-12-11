import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.feature)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.libs.parental)
        }
        jvmTest.dependencies {
            implementation(libs.jetbrains.compose.ui.test)
            implementation(compose.desktop.currentOs)
        }
    }
}

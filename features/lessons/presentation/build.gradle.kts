import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.feature)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.lessons.domain)
            implementation(projects.libs.chessboard)
            // Finishing one counts as a practice day, and the home shows the streak (features/medals).
            implementation(projects.features.medals.domain)
        }
        jvmTest.dependencies {
            implementation(libs.jetbrains.compose.ui.test)
            implementation(compose.desktop.currentOs)
        }
    }
}

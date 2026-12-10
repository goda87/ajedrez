import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.feature)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.puzzles.domain)
            implementation(projects.libs.chessboard)
            // Finishing one counts as a practice day, and the home shows the streak (features/medals).
            implementation(projects.features.medals.domain)
            // The coach explains the solution with its own sentences.
            implementation(projects.libs.coachui)
        }
        jvmTest.dependencies {
            implementation(libs.jetbrains.compose.ui.test)
            implementation(compose.desktop.currentOs)
        }
    }
}

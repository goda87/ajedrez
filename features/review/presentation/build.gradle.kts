import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.feature)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.review.domain)
            // The games to review are the play feature's: the current one and the archive.
            implementation(projects.features.play.domain)
            // Whose games: the active profile decides which side is "you".
            implementation(projects.features.profiles.domain)
            implementation(projects.libs.chessboard)
            implementation(projects.libs.coachui)
        }
        jvmTest.dependencies {
            implementation(libs.jetbrains.compose.ui.test)
            implementation(compose.desktop.currentOs)
        }
    }
}

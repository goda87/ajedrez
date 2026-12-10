import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.feature)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.play.domain)
            // The players of a game are profiles: their nicknames name the sides.
            implementation(projects.features.profiles.domain)
            implementation(projects.libs.chessboard)
            // The in-game coach (plan 3.3): reviews, hints and threats come straight from the coach library.
            implementation(projects.libs.coachui)
        }
        jvmTest.dependencies {
            implementation(libs.jetbrains.compose.ui.test)
            implementation(compose.desktop.currentOs)
        }
    }
}

import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.kmp.compose)
    alias(libs.plugins.jetbrains.compose)
}

// The coach's face and voice, shared by the in-game coach (features/play) and the game review (features/review):
// avatar, motif sentences and move-classification labels. libs/coach itself stays free of Compose.
kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            api(projects.libs.coach)
            implementation(projects.libs.designsystem)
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

// Public: the features' tests check the coach's sentences against these strings.
compose.resources {
    publicResClass = true
}

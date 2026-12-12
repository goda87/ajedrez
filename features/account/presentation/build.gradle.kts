import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.feature)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.account.domain)
            // Linking online children to the device's players ("¿Quién juega?").
            implementation(projects.features.profiles.domain)
            implementation(projects.libs.chessboard)
            implementation(projects.libs.parental)
            // Terms.CURRENT_VERSION, shown next to the consent.
            implementation(projects.libs.apiContract)
        }
        commonTest.dependencies {
            implementation(projects.libs.storage)
        }
        jvmTest.dependencies {
            implementation(libs.jetbrains.compose.ui.test)
            implementation(compose.desktop.currentOs)
        }
    }
}

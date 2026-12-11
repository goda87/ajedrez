import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.feature)
    alias(libs.plugins.jetbrains.compose)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.settings.domain)
            implementation(projects.libs.parental)
        }
        commonTest.dependencies {
            implementation(projects.libs.storage)
        }
    }
}

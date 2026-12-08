import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.metro)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.settings.domain)
        }
    }
}

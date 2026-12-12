import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.metro)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.online.domain)
            // The active player ("¿Quién juega?") picks which online session plays.
            implementation(projects.features.profiles.domain)
            implementation(projects.libs.apiClient)
            implementation(projects.libs.coroutines)
            implementation(projects.libs.logging)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.turbine)
            implementation(projects.libs.parental)
        }
    }
}

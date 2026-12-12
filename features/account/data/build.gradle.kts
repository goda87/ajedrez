import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.metro)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.account.domain)
            implementation(projects.libs.apiClient)
            implementation(projects.libs.coroutines)
            implementation(projects.libs.logging)
            implementation(projects.features.profiles.domain)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(projects.libs.parental)
        }
    }
}

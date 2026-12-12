import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.metro)
    alias(libs.plugins.kotlin.serialization)
}

// The only way to the backend (ADR-0008): every request goes through the online gate, closed by default.
kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            api(projects.libs.network)
            api(projects.libs.apiContract)
            api(projects.libs.storage)
            implementation(projects.libs.parental)
            implementation(projects.libs.coroutines)
            implementation(projects.libs.logging)
            implementation(libs.ktor.client.websockets)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.turbine)
        }
    }
}

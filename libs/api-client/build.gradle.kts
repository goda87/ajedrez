import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.metro)
}

// The only way to the backend (ADR-0008): every request goes through the online gate, closed by default.
kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            api(projects.libs.network)
            implementation(projects.libs.parental)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(projects.libs.storage)
        }
    }
}

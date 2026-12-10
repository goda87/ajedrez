import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.metro)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            implementation(projects.features.puzzles.domain)
            // Progress is kept per profile.
            implementation(projects.features.profiles.domain)
            implementation(projects.libs.coroutines)
            implementation(projects.libs.di)
            implementation(projects.libs.logging)
            implementation(projects.libs.storage)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

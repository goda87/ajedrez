import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    // Only for `@Inject` on use cases — domain stays free of any other framework.
    alias(libs.plugins.template.metro)
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            api(projects.libs.chess)
            // libs/coach is pure Kotlin like libs/chess (no Compose, no Ktor): its GameAnalysis is what a review is.
            api(projects.libs.coach)
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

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
            // libs/chess is pure Kotlin: its Game/Position are this domain's vocabulary.
            api(projects.libs.chess)
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

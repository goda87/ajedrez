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
            api(libs.kotlinx.coroutines.core)
            // The daily puzzle changes with the date.
            api(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

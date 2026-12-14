import buildlogic.configureTargets
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.kotlin.serialization)
}

// What the app and the server say to each other: DTOs, events and error codes. kotlinx-serialization only — no
// Compose, Ktor or Metro: the server depends on this module too.
kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    configureTargets {
        jvm()
        wasmJs { browser() }
        // The Cloudflare Workers backend (docs/plans/05b-backend-cloudflare.md) runs on Kotlin/JS.
        js { nodejs() }
        iosArm64()
        iosSimulatorArm64()
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

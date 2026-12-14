import buildlogic.configureTargets
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.template.kmp.library)
}

// Pure Kotlin: no Compose, Ktor or Metro. The server (phase 5) depends on this module too (ADR-0005).
kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    configureTargets {
        jvm()
        wasmJs {
            browser()
            // Pure logic: also run its tests on Node (`wasmJsNodeTest`), which needs no headless browser.
            nodejs()
        }
        // The Cloudflare Workers backend (docs/plans/05b-backend-cloudflare.md) runs on Kotlin/JS.
        js {
            nodejs {
                // Perft of the deeper positions takes a few seconds on a busy machine: Mocha's default is 2 s.
                testTask { useMocha { timeout = "30s" } }
            }
        }
        iosArm64()
        iosSimulatorArm64()
    }

    sourceSets {
        commonMain.dependencies {
            // Never exposed: kchesslib types stay `internal` to this module.
            implementation(libs.kchesslib)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

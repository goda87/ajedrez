import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.metro)
}

// Chess engines behind `ChessEngine` (ADR-0006): Stockfish and the Kotlin bots for beginners.
// No Compose and no Ktor: the coach (and maybe the server) consume this module.
kotlin {
    configureTargets()

    sourceSets {
        commonMain.dependencies {
            api(projects.libs.chess)
            implementation(projects.libs.coroutines)
            implementation(projects.libs.logging)
        }
        // Stockfish 18 (GPL-3) as a JNI/C++ library. The browser gets the npm build in a Web Worker instead
        // (wasmJsMain): see the PHASE_LOG entry on the engine spike.
        named("nonWebMain").dependencies {
            implementation(libs.stockfish.multiplatform.lite)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

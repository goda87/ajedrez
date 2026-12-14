rootProject.name = "Ajedrez"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    // No `repositoriesMode`: the Kotlin/Wasm plugin adds project-level repositories for its Node.js and
    // Binaryen toolchains, which FAIL_ON_PROJECT_REPOS rejects.
    repositories {
        google()
        mavenCentral()
    }
}

// Shells — everything that ships on its own lives under `apps/`.
include(":apps:app")
include(":apps:android-app")
include(":apps:ios-app")
include(":apps:desktop-app")
include(":apps:web-app")

// Features — one vertical slice each: domain → data → presentation.
include(":features:play:domain")
include(":features:play:data")
include(":features:play:presentation")
include(":features:profiles:domain")
include(":features:profiles:data")
include(":features:profiles:presentation")
include(":features:review:domain")
include(":features:review:data")
include(":features:review:presentation")
include(":features:puzzles:domain")
include(":features:puzzles:data")
include(":features:puzzles:presentation")
include(":features:lessons:domain")
include(":features:lessons:data")
include(":features:lessons:presentation")
include(":features:medals:domain")
include(":features:medals:data")
include(":features:medals:presentation")
include(":features:credits:presentation")
include(":features:account:domain")
include(":features:account:data")
include(":features:account:presentation")
include(":features:online:domain")
include(":features:online:data")
include(":features:online:presentation")
include(":features:settings:domain")
include(":features:settings:data")
include(":features:settings:presentation")

// Libraries — cross-cutting building blocks. Never depend on a feature.
include(":libs:chess")
include(":libs:chessboard")
include(":libs:engine")
include(":libs:coach")
include(":libs:coachui")
include(":libs:coroutines")
include(":libs:designsystem")
include(":libs:di")
include(":libs:logging")
include(":libs:api-contract")
include(":libs:api-client")
include(":libs:navigation")
include(":libs:parental")
include(":libs:network")
include(":libs:storage")
include(":tools:bot-arena")
include(":tools:puzzle-pack")

// The backend (phase 5, ADR-0007): a JVM application, never part of apps/app.
include(":server")
include(":server:core")
include(":server:workers")

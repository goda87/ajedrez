import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
}

// Small persistent key-value storage. The implementation is chosen by each shell and enters its graph through
// the `@DependencyGraph.Factory` (ADR-0004); features only see `KeyValueStore`.
kotlin {
    configureTargets()

    sourceSets {
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

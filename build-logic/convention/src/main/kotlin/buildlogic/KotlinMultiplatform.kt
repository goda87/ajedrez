package buildlogic

import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

/**
 * Declares the module's Kotlin targets. Every KMP module calls it from its own build file:
 *
 * ```kotlin
 * kotlin {
 *     configureTargets()                        // android (from the plugin) + jvm + wasmJs + iOS
 *     configureTargets { jvm(); iosArm64() }    // a narrower set, when a module genuinely needs one
 * }
 * ```
 *
 * The Android target is not declared here: `template.kmp.library` applies the Android KMP library plugin,
 * which owns it.
 *
 * Besides Kotlin's default hierarchy (`appleMain`, `iosMain`, `webMain`, …) two intermediate source sets
 * exist for code shared by a subset of targets:
 * - `nonAndroidMain` — jvm + wasmJs + iOS
 * - `nonIosMain` — android + jvm + wasmJs
 * - `nonWebMain` — android + jvm + iOS (native code that the browser cannot load, e.g. a JNI/C++ engine)
 */
@OptIn(ExperimentalWasmDsl::class, ExperimentalKotlinGradlePluginApi::class)
public fun KotlinMultiplatformExtension.configureTargets(
    configure: (KotlinMultiplatformExtension.() -> Unit)? = null,
) {
    applyDefaultHierarchyTemplate {
        common {
            group("nonAndroid") {
                withJvm()
                withWasmJs()
                withIos()
            }
            group("nonIos") {
                withCompilations { it.platformType == KotlinPlatformType.androidJvm }
                withJvm()
                withWasmJs()
            }
            group("nonWeb") {
                withCompilations { it.platformType == KotlinPlatformType.androidJvm }
                withJvm()
                withIos()
            }
        }
    }
    if (configure != null) {
        configure()
    } else {
        jvm()
        wasmJs {
            browser()
        }
        iosArm64()
        iosSimulatorArm64()
    }
}

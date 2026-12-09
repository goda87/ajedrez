package buildlogic.plugin

import buildlogic.defaultNamespace
import buildlogic.id
import buildlogic.libs
import buildlogic.warningsAsErrors
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.tasks.AbstractKotlinCompileTool
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

/**
 * `template.kmp.library` — the base of every KMP module.
 *
 * Applies Kotlin Multiplatform + the Android KMP library plugin (which owns the Android target), turns on
 * explicit API mode, wires Detekt/Spotless and gives the module a default Android namespace derived from its
 * path. Targets are **not** declared here: each module calls `kotlin { configureTargets() }`, so a module can
 * narrow its target set when it genuinely needs to.
 */
public class KmpLibraryPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = target.run {
        apply {
            plugin(libs.plugins.kotlin.multiplatform.id)
            plugin(libs.plugins.android.kotlin.multiplatform.library.id)
            plugin(libs.plugins.android.lint.id)
        }
        apply<CodeQualityPlugin>()

        configure<KotlinMultiplatformExtension> {
            explicitApi()
            compilerOptions {
                allWarningsAsErrors.set(warningsAsErrors)
                freeCompilerArgs.addAll(
                    "-Xexpect-actual-classes",
                )
            }

            (this as ExtensionAware).extensions.configure(KotlinMultiplatformAndroidLibraryTarget::class.java) {
                if (namespace == null) namespace = defaultNamespace()
                compileSdk = libs.versions.compileSdk.get().toInt()
                minSdk = libs.versions.minSdk.get().toInt()
                compilerOptions.jvmTarget.set(JvmTarget.fromTarget(libs.versions.java.get()))
                // Without this the Android target never compiles or runs `commonTest` (the plugin only
                // warns). Enabled only where there are tests, so test-less modules stay cheap.
                if (file("src/commonTest").exists() || file("src/androidHostTest").exists()) {
                    withHostTest {}
                }
                // The Android KMP library plugin packages no resources unless asked to, and Compose resources
                // travel as Android assets: without this the APK has none and the first `stringResource` crashes
                // ("Missing resource with path: composeResources/…"). Only modules that own resources pay for it.
                pluginManager.withPlugin(libs.plugins.jetbrains.compose.id) {
                    androidResources.enable = true
                }
            }
        }

        // Opt in to the experimental coroutines APIs only where coroutines are on the classpath; a blanket
        // `-opt-in` makes every module without them warn that the marker is unresolved.
        tasks.withType<AbstractKotlinCompileTool<*>>().configureEach {
            if (this is KotlinCompilationTask<*>) {
                compilerOptions.optIn.addAll(
                    libraries.elements.map { files ->
                        if (files.any { "kotlinx-coroutines-core" in it.asFile.name }) {
                            listOf("kotlinx.coroutines.ExperimentalCoroutinesApi")
                        } else {
                            emptyList()
                        }
                    },
                )
            }
        }
    }
}

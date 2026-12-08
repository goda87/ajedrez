package buildlogic.plugin

import buildlogic.id
import buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.project
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * `template.kmp.feature` — a feature's `presentation` module.
 *
 * Library + Compose + Metro + serialization (routes are `@Serializable`), plus the libraries every screen
 * needs: navigation, the design system, logging, coroutines and the multiplatform back handler. What a module
 * still declares itself: `configureTargets()` and its own `domain` dependency.
 */
public class KmpFeaturePlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = target.run {
        apply<KmpLibraryPlugin>()
        apply<KmpComposePlugin>()
        apply<MetroPlugin>()
        pluginManager.apply(libs.plugins.kotlin.serialization.id)

        configure<KotlinMultiplatformExtension> {
            sourceSets.commonMain.dependencies {
                implementation(project(":libs:coroutines"))
                implementation(project(":libs:designsystem"))
                implementation(project(":libs:logging"))
                implementation(project(":libs:navigation"))
                implementation(libs.jetbrains.navigationevent.compose)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.core)
            }
            sourceSets.commonTest.dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.turbine)
            }
        }
    }
}

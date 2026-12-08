package buildlogic.plugin

import buildlogic.appIdentity
import buildlogic.id
import buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.compose.ComposeExtension
import org.jetbrains.compose.resources.ResourcesExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * `template.kmp.compose` — Compose Multiplatform UI in a KMP module.
 *
 * Applies the Compose compiler and the UI/lifecycle runtime. It deliberately does **not** apply
 * `org.jetbrains.compose` (resources): that plugin registers ~100 tasks per module whether or not the module
 * owns resources, so a module with `composeResources/` applies `alias(libs.plugins.jetbrains.compose)` itself.
 */
public class KmpComposePlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = target.run {
        pluginManager.apply(libs.plugins.compose.compiler.id)

        pluginManager.withPlugin(libs.plugins.kotlin.multiplatform.id) {
            configure<KotlinMultiplatformExtension> {
                sourceSets.commonMain.dependencies {
                    implementation(libs.jetbrains.compose.runtime)
                    implementation(libs.jetbrains.compose.foundation)
                    implementation(libs.jetbrains.compose.ui)
                    implementation(libs.jetbrains.compose.material3)
                    implementation(libs.jetbrains.compose.components.resources)
                    implementation(libs.jetbrains.compose.ui.tooling.preview)
                    // Declared explicitly so every UI module pins the catalog's lifecycle version instead of the
                    // older one Compose and metrox drag in transitively.
                    implementation(libs.androidx.lifecycle.runtime.compose)
                    implementation(libs.androidx.lifecycle.viewmodel.compose)
                }
            }
            // Android Studio preview rendering only.
            configurations.findByName("androidRuntimeClasspath")?.let {
                dependencies { add(it.name, libs.compose.ui.tooling) }
            }
        }

        // The default `Res` package is derived from the module *name*, so `features/home/presentation` and
        // `features/settings/presentation` would both generate `presentation.generated.resources.Res` and clash
        // in every app. Derive it from the full path instead: `com.goda87.ajedrez.home.presentation.resources`.
        pluginManager.withPlugin(libs.plugins.jetbrains.compose.id) {
            extensions.getByType<ComposeExtension>().extensions.configure<ResourcesExtension> {
                packageOfResClass = resPackage()
            }
        }
    }

    private fun Project.resPackage(): String {
        val segments = path.removePrefix(":").split(":").drop(1).map { it.replace("-", "") }
        return (listOf(appIdentity.basePackage) + segments + "resources").joinToString(".")
    }
}

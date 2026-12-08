package buildlogic.plugin

import buildlogic.id
import buildlogic.libs
import dev.zacsweers.metro.gradle.ExperimentalMetroGradleApi
import dev.zacsweers.metro.gradle.MetroPluginExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.project
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * `template.metro` — Metro DI.
 *
 * Adds `:libs:di` (scopes and qualifiers) everywhere, and `metrox-viewmodel-compose` (`metroViewModel()`,
 * `@ViewModelKey`) in modules that also use Compose. Works for KMP and plain JVM modules alike.
 */
@OptIn(ExperimentalMetroGradleApi::class)
public class MetroPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = target.run {
        pluginManager.apply(libs.plugins.metro.id)

        configure<MetroPluginExtension> {
            generateContributionProviders.set(true)
        }

        if (path != ":libs:di") addDependency(dependencies.project(":libs:di"))
        pluginManager.withPlugin(libs.plugins.compose.compiler.id) {
            addDependency(libs.metrox.viewmodel.compose)
        }
    }

    private fun Project.addDependency(notation: Any) {
        pluginManager.withPlugin(libs.plugins.kotlin.multiplatform.id) {
            extensions.configure<KotlinMultiplatformExtension> {
                sourceSets.commonMain.dependencies { implementation(notation) }
            }
        }
        pluginManager.withPlugin(libs.plugins.kotlin.jvm.id) {
            dependencies { add("implementation", notation) }
        }
        pluginManager.withPlugin(libs.plugins.android.application.id) {
            dependencies { add("implementation", notation) }
        }
    }
}

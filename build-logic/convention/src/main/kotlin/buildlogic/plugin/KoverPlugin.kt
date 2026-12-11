package buildlogic.plugin

import buildlogic.id
import buildlogic.libs
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * `template.kover` — coverage, aggregated over every module from the project that applies it (the Android
 * shell). `./gradlew :apps:android-app:koverHtmlReport`.
 */
public class KoverPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = target.run {
        pluginManager.apply(libs.plugins.kover.id)

        configure<KoverProjectExtension> {
            merge {
                // Container projects (`:apps`, `:features`, `:libs`) have no build script and no Kover. The server
                // ships on its own, and as a direct child of the root it is configured before the Android shell,
                // which Kover's merge cannot hook into any more.
                allProjects { project ->
                    project != project.rootProject && project.buildFile.exists() && project.path != ":server"
                }
                createVariant("unitTest") {
                    add("debug", optional = true)
                    add("jvm", optional = true)
                }
            }
            reports {
                filters.excludes {
                    classes(
                        // Metro
                        $$"*$Metro*",
                        "*MetroFactory*",
                        // Compose
                        "*ComposableSingletons*",
                        "*.generated.resources.*",
                        // Generated build config
                        "*.AppBuildConfig",
                    )
                    annotatedBy(
                        "androidx.compose.runtime.Composable",
                        "dev.zacsweers.metro.ContributesTo",
                    )
                }
            }
        }
    }
}

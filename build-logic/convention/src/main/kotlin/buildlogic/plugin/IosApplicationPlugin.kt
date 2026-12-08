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
 * `template.ios.application` — the iOS shell: a KMP module that compiles the iOS dependency graph and
 * packages everything as the static `Shared.framework` the Xcode project (`iosApp/`) links.
 *
 * `org.jetbrains.compose` is applied here (and nowhere else by default) because it is what copies every
 * dependency's `composeResources` into the app bundle during `embedAndSignAppleFrameworkForXcode`. AGP merges
 * them on Android; nothing does on iOS without it, and the app ships with no strings or images.
 */
public class IosApplicationPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = target.run {
        pluginManager.apply(libs.plugins.kotlin.multiplatform.id)
        pluginManager.apply(libs.plugins.jetbrains.compose.id)
        apply<KmpComposePlugin>()
        apply<MetroPlugin>()
        apply<CodeQualityPlugin>()

        configure<KotlinMultiplatformExtension> {
            listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
                iosTarget.binaries.framework {
                    baseName = FRAMEWORK_NAME
                    isStatic = true
                }
            }

            sourceSets.iosMain.dependencies {
                implementation(project(":apps:app"))
                // The HTTP engine is the shell's decision, never a library's.
                implementation(libs.ktor.client.darwin)
            }
        }
    }

    private companion object {
        /** `import Shared` in Swift. Renaming it means renaming the import in `iosApp/` too. */
        const val FRAMEWORK_NAME = "Shared"
    }
}

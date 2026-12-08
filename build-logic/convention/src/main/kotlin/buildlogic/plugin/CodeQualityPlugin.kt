package buildlogic.plugin

import com.diffplug.gradle.spotless.SpotlessExtension
import com.diffplug.gradle.spotless.SpotlessPlugin
import io.gitlab.arturbosch.detekt.DetektPlugin
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure

/**
 * `template.codequality` — Detekt + Spotless (ktlint). Applied by every other convention plugin, so module
 * build files never mention it. Rules: `.detekt/config.yml` and `.editorconfig` at the repository root.
 */
public class CodeQualityPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = target.run {
        apply<DetektPlugin>()
        configure<DetektExtension> {
            config.setFrom(rootProject.files(".detekt/config.yml"))
            buildUponDefaultConfig = true
            parallel = true
            // Every source set of a KMP module (commonMain, androidMain, iosMain, commonTest, …).
            source.setFrom(files("src"))
        }

        apply<SpotlessPlugin>()
        configure<SpotlessExtension> {
            kotlin {
                target("src/**/*.kt")
                ktlint()
                trimTrailingWhitespace()
                endWithNewline()
            }
            kotlinGradle {
                target("*.gradle.kts")
                ktlint()
                trimTrailingWhitespace()
                endWithNewline()
            }
        }
    }
}

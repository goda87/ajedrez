package buildlogic

import org.gradle.accessors.dm.LibrariesForLibs
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.the
import org.gradle.plugin.use.PluginDependency

/** The `libs` version catalog, typed, from inside a convention plugin. */
internal val Project.libs: LibrariesForLibs get() = the<LibrariesForLibs>()

/** The plugin id behind a catalog alias: `plugin(libs.plugins.metro.id)`. */
internal val Provider<PluginDependency>.id: String get() = get().pluginId

/** Whether `-PwarningsAsErrors=true` (or the same key in `~/.gradle/gradle.properties`) is set. */
internal val Project.warningsAsErrors: Provider<Boolean>
    get() = providers.gradleProperty("warningsAsErrors").map(String::toBoolean).orElse(false)

package buildlogic

import org.gradle.api.GradleException
import org.gradle.api.Project

/**
 * The app's identity, read from the root `gradle.properties` (`APP_*` keys).
 *
 * One source for every shell — the Android `applicationId`, the desktop package name and the generated
 * `AppBuildConfig` all come from here, so they cannot drift. `scripts/rename_project.sh` rewrites the keys.
 */
public data class AppIdentity(
    val name: String,
    val applicationId: String,
    val basePackage: String,
    val versionName: String,
    val versionCode: Int,
    val apiBaseUrl: String,
)

public val Project.appIdentity: AppIdentity
    get() = AppIdentity(
        name = requiredProperty("APP_NAME"),
        applicationId = requiredProperty("APP_ID"),
        basePackage = requiredProperty("APP_PACKAGE"),
        versionName = requiredProperty("APP_VERSION_NAME"),
        versionCode = requiredProperty("APP_VERSION_CODE").toInt(),
        apiBaseUrl = requiredProperty("APP_API_BASE_URL"),
    )

private fun Project.requiredProperty(key: String): String =
    providers.gradleProperty(key).orNull?.takeIf(String::isNotBlank)
        ?: throw GradleException("Missing `$key` in gradle.properties — see the App identity block there.")

/**
 * Default Android namespace for a module, derived from its Gradle path:
 * `:features:home:data` → `com.goda87.ajedrez.features.home.data`. Modules may still set their own.
 */
internal fun Project.defaultNamespace(): String =
    appIdentity.basePackage + "." + path.removePrefix(":").replace(":", ".").replace("-", "_")

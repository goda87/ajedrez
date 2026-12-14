package buildlogic.plugin

import buildlogic.appIdentity
import buildlogic.id
import buildlogic.libs
import buildlogic.warningsAsErrors
import com.android.build.api.dsl.ApplicationExtension
import java.util.Properties
import org.gradle.api.GradleException
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.project
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/**
 * `template.android.application` — the Android shell.
 *
 * Identity (`applicationId`, label, versions) comes from `gradle.properties` via [appIdentity]. Release
 * signing reads `secrets/keystore.properties` when present:
 *
 * ```properties
 * storeFile=secrets/release.jks
 * storePassword=…
 * keyAlias=…
 * keyPassword=…
 * ```
 *
 * Without it, release builds are signed with the debug key so `assembleRelease` stays usable locally — never
 * ship that. `bundleRelease` (what goes to the store) refuses to run without the keystore or with a backend URL
 * that is not HTTPS.
 */
public class AndroidApplicationPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = target.run {
        pluginManager.apply(libs.plugins.android.application.id)
        pluginManager.apply(libs.plugins.compose.compiler.id)
        apply<MetroPlugin>()
        apply<CodeQualityPlugin>()

        val identity = appIdentity
        val javaVersion = JavaVersion.toVersion(libs.versions.java.get())

        extensions.configure<ApplicationExtension> {
            compileSdk = libs.versions.compileSdk.get().toInt()

            defaultConfig {
                applicationId = identity.applicationId
                minSdk = libs.versions.minSdk.get().toInt()
                targetSdk = libs.versions.targetSdk.get().toInt()
                versionCode = identity.versionCode
                versionName = identity.versionName
                resValue("string", "app_name", identity.name)
            }

            buildFeatures {
                compose = true
                buildConfig = true
                resValues = true
            }

            compileOptions {
                sourceCompatibility = javaVersion
                targetCompatibility = javaVersion
            }

            packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"

            val keystore = rootProject.file("secrets/keystore.properties")
            signingConfigs {
                if (keystore.exists()) {
                    create("release") {
                        val props = Properties().apply { keystore.inputStream().use(::load) }
                        storeFile = rootProject.file(props.getProperty("storeFile"))
                        storePassword = props.getProperty("storePassword")
                        keyAlias = props.getProperty("keyAlias")
                        keyPassword = props.getProperty("keyPassword")
                    }
                }
            }

            buildTypes {
                debug {
                    applicationIdSuffix = ".debug"
                    versionNameSuffix = "-debug"
                }
                release {
                    isMinifyEnabled = true
                    isShrinkResources = true
                    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
                    signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
                }
            }
        }

        // Captured as plain values so the check stays configuration-cache safe.
        val releaseKeystoreExists = rootProject.file("secrets/keystore.properties").exists()
        val apiBaseUrl = identity.apiBaseUrl
        tasks.matching { it.name == "bundleRelease" }.configureEach {
            doFirst {
                if (!releaseKeystoreExists) {
                    throw GradleException("bundleRelease needs secrets/keystore.properties: it would be debug-signed.")
                }
                if (!apiBaseUrl.startsWith("https://")) {
                    throw GradleException("bundleRelease needs an https:// APP_API_BASE_URL, not `$apiBaseUrl`.")
                }
            }
        }

        extensions.configure<KotlinAndroidProjectExtension> {
            compilerOptions {
                jvmTarget.set(JvmTarget.fromTarget(libs.versions.java.get()))
                allWarningsAsErrors.set(warningsAsErrors)
            }
        }

        dependencies {
            add("implementation", project(":apps:app"))
            add("implementation", libs.androidx.activity.compose)
            add("implementation", libs.androidx.core.ktx)
            add("implementation", libs.androidx.core.splashscreen)
            add("implementation", libs.jetbrains.compose.runtime)
            add("implementation", libs.jetbrains.compose.ui)
            // The HTTP engine is the shell's decision, never a library's.
            add("implementation", libs.ktor.client.okhttp)
        }
    }
}

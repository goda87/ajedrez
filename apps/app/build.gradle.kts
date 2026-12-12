import buildlogic.appIdentity
import buildlogic.configureTargets
import buildlogic.tasks.GenerateBuildConfigTask

plugins {
    alias(libs.plugins.template.kmp.library)
    alias(libs.plugins.template.kmp.compose)
    alias(libs.plugins.template.metro)
}

// `AppBuildConfig` — the multiplatform BuildConfig: app identity from gradle.properties, readable in commonMain.
val generateBuildConfig = tasks.register<GenerateBuildConfigTask>("generateBuildConfig") {
    val identity = appIdentity
    packageName.set("com.goda87.ajedrez.app.config")
    objectName.set("AppBuildConfig")
    stringFields.set(
        mapOf(
            "APP_NAME" to identity.name,
            "VERSION_NAME" to identity.versionName,
            "API_BASE_URL" to identity.apiBaseUrl,
        ),
    )
    intFields.set(mapOf("VERSION_CODE" to identity.versionCode))
    outputDir.set(layout.buildDirectory.dir("generated/buildConfig"))
}

kotlin {
    configureTargets()

    sourceSets {
        commonMain {
            kotlin.srcDir(generateBuildConfig)

            // **`api`, not `implementation` — and that is load-bearing.** Metro discovers contributions on the
            // compile classpath of the module that *declares* the @DependencyGraph, which is each shell. A
            // module listed here with `implementation` contributes nothing to any graph, and the symptom is a
            // `[Metro/MissingBinding]` in a shell. Every module listed here must also be constructible on every
            // target, because every shell's graph validates all of it.
            dependencies {
                api(projects.features.play.data)
                api(projects.features.play.domain)
                api(projects.features.play.presentation)
                api(projects.features.profiles.data)
                api(projects.features.profiles.domain)
                api(projects.features.profiles.presentation)
                api(projects.features.review.data)
                api(projects.features.review.domain)
                api(projects.features.review.presentation)
                api(projects.features.puzzles.data)
                api(projects.features.puzzles.domain)
                api(projects.features.puzzles.presentation)
                api(projects.features.lessons.data)
                api(projects.features.lessons.domain)
                api(projects.features.lessons.presentation)
                api(projects.features.medals.data)
                api(projects.features.medals.domain)
                api(projects.features.medals.presentation)
                api(projects.features.credits.presentation)
                api(projects.features.account.data)
                api(projects.features.account.domain)
                api(projects.features.account.presentation)
                api(projects.features.online.data)
                api(projects.features.online.domain)
                api(projects.features.online.presentation)
                api(projects.features.settings.data)
                api(projects.features.settings.domain)
                api(projects.features.settings.presentation)
                api(projects.libs.apiClient)
                api(projects.libs.coach)
                api(projects.libs.coachui)
                api(projects.libs.coroutines)
                api(projects.libs.designsystem)
                api(projects.libs.di)
                api(projects.libs.engine)
                api(projects.libs.logging)
                api(projects.libs.navigation)
                api(projects.libs.network)
                api(projects.libs.parental)
                api(projects.libs.storage)
                api(libs.metrox.viewmodel.compose)
            }
        }
    }
}

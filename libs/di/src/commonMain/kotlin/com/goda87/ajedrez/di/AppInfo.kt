package com.goda87.ajedrez.di

/**
 * Identity of the running app, provided by the composition root (`:apps:app`) from the generated
 * `AppBuildConfig`. Features read it instead of depending on the app module.
 */
public data class AppInfo(
    val name: String,
    val versionName: String,
    val versionCode: Int,
)

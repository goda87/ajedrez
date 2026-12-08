plugins {
    alias(libs.plugins.template.android.application)
    alias(libs.plugins.template.kover)
}

// Identity, build types, signing and dependencies come from `template.android.application`
// (build-logic/.../AndroidApplicationPlugin.kt) and the APP_* keys in gradle.properties.
android {
    namespace = "com.goda87.ajedrez.android"
}

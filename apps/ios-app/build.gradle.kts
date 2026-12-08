plugins {
    alias(libs.plugins.template.ios.application)
}

// The iOS framework (`Shared`), its dependencies and the resource packaging come from
// `template.ios.application` (build-logic/.../IosApplicationPlugin.kt). The Xcode project is in iosApp/.

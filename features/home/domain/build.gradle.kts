import buildlogic.configureTargets

plugins {
    alias(libs.plugins.template.kmp.library)
    // Only for `@Inject` on use cases — domain stays free of any other framework.
    alias(libs.plugins.template.metro)
}

kotlin {
    configureTargets()
}

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "buildlogic"

java {
    sourceCompatibility = JavaVersion.toVersion(libs.versions.java.get())
    targetCompatibility = JavaVersion.toVersion(libs.versions.java.get())
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(libs.versions.java.get())
    }
}

dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.compose.compiler.gradle.plugin)
    compileOnly(libs.jetbrains.compose.gradle.plugin)

    implementation(libs.metro.gradle.plugin)
    implementation(libs.detekt.gradle.plugin)
    implementation(libs.spotless.gradle.plugin)
    implementation(libs.kover.gradle.plugin)

    // Makes the generated `libs` accessor visible to plugin code: https://github.com/gradle/gradle/issues/15383
    implementation(files(libs.javaClass.superclass.protectionDomain.codeSource.location))
}

gradlePlugin {
    plugins {
        register("kmpLibrary") {
            id = "template.kmp.library"
            implementationClass = "buildlogic.plugin.KmpLibraryPlugin"
        }
        register("kmpCompose") {
            id = "template.kmp.compose"
            implementationClass = "buildlogic.plugin.KmpComposePlugin"
        }
        register("kmpFeature") {
            id = "template.kmp.feature"
            implementationClass = "buildlogic.plugin.KmpFeaturePlugin"
        }
        register("metro") {
            id = "template.metro"
            implementationClass = "buildlogic.plugin.MetroPlugin"
        }
        register("codeQuality") {
            id = "template.codequality"
            implementationClass = "buildlogic.plugin.CodeQualityPlugin"
        }
        register("kover") {
            id = "template.kover"
            implementationClass = "buildlogic.plugin.KoverPlugin"
        }
        register("androidApplication") {
            id = "template.android.application"
            implementationClass = "buildlogic.plugin.AndroidApplicationPlugin"
        }
        register("iosApplication") {
            id = "template.ios.application"
            implementationClass = "buildlogic.plugin.IosApplicationPlugin"
        }
    }
}

import java.net.URI
import java.security.MessageDigest
import java.util.Base64
import javax.inject.Inject
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.template.metro)
    alias(libs.plugins.template.codequality)
}

/**
 * Downloads files from an npm tarball and checks its integrity hash. Used for Stockfish's browser build (GPL-3):
 * the engine binary is served by our own site instead of a CDN, and never committed to the repo.
 */
abstract class FetchNpmFiles : DefaultTask() {
    @get:Input abstract val tarballUrl: Property<String>

    /** The `dist.integrity` value published by npm (`sha512-<base64>`). */
    @get:Input abstract val integrity: Property<String>

    /** Paths inside the tarball, copied flat into [outputDir]/[targetFolder]. */
    @get:Input abstract val files: ListProperty<String>

    @get:Input abstract val targetFolder: Property<String>

    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @get:Inject abstract val archives: ArchiveOperations

    @get:Inject abstract val fs: FileSystemOperations

    @TaskAction
    fun fetch() {
        val tarball = temporaryDir.resolve("package.tgz")
        URI(tarballUrl.get()).toURL().openStream().use { input -> tarball.outputStream().use(input::copyTo) }
        val digest = MessageDigest.getInstance("SHA-512").digest(tarball.readBytes())
        val actual = "sha512-" + Base64.getEncoder().encodeToString(digest)
        check(actual == integrity.get()) { "Integrity mismatch for ${tarballUrl.get()}: $actual" }
        val wanted = files.get().toSet()
        fs.delete { delete(outputDir) }
        fs.copy {
            from(archives.tarTree(archives.gzip(tarball))) {
                include { it.isDirectory || it.relativePath.pathString in wanted }
                eachFile { relativePath = RelativePath(true, targetFolder.get(), name) }
                includeEmptyDirs = false
            }
            into(outputDir)
        }
    }
}

val fetchStockfishWeb by tasks.registering(FetchNpmFiles::class) {
    tarballUrl = "https://registry.npmjs.org/stockfish/-/stockfish-18.0.5.tgz"
    integrity = "sha512-2A8mrlrYT8ovf4y8GIrmzOQZCC2kf01hPeM4xrVZdBeFC/LoZj+MgYLyrwdKXDQWubx1RCiKU9dFDGeDutuT3A=="
    // Single-threaded lite build: no SharedArrayBuffer, so no COOP/COEP headers needed (libs/engine).
    files = listOf(
        "package/bin/stockfish-18-lite-single.js",
        "package/bin/stockfish-18-lite-single.wasm",
        "package/Copying.txt",
    )
    targetFolder = "stockfish"
    outputDir = layout.buildDirectory.dir("generated/stockfish-web")
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("webApp")
        browser {
            commonWebpackConfig {
                outputFileName = "webApp.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain {
            resources.srcDir(fetchStockfishWeb)
            dependencies {
                implementation(projects.apps.app)
                implementation(libs.jetbrains.compose.runtime)
                implementation(libs.jetbrains.compose.ui)
                // The HTTP engine is the shell's decision, never a library's.
                implementation(libs.ktor.client.js)
            }
        }
    }
}

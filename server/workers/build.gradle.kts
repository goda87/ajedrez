// The Cloudflare host of the backend (docs/plans/05b-backend-cloudflare.md, ADR-0009): :server:core compiled to
// JavaScript and run inside one Durable Object. `worker/index.js` is the JavaScript glue the runtime requires;
// `wrangler.toml` deploys both. The Ktor host (:server) stays as the alternative.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.template.codequality)
}

kotlin {
    explicitApi()
    js {
        // Plain ES modules for wrangler (esbuild) to bundle: no Node or browser runner.
        nodejs {
            testTask { useMocha { timeout = "30s" } }
        }
        useEsModules()
        outputModuleName = "ajedrez-worker"
        binaries.library()
    }

    sourceSets {
        jsMain.dependencies {
            implementation(projects.server.core)
        }
        jsTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

/** The JavaScript wrangler bundles: `worker/kotlin/`, ignored by git. `npm run build` runs it. */
val assembleWorker = tasks.register<Sync>("assembleWorker") {
    description = "Builds the Kotlin/JS half of the Cloudflare Worker into worker/kotlin/."
    group = "build"
    from(tasks.named("jsProductionLibraryCompileSync"))
    into(layout.projectDirectory.dir("worker/kotlin"))
}

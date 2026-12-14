// What both backends share (docs/plans/05b-backend-cloudflare.md): the SQLite schema, the services that apply the
// rules (accounts, clubs, invitations, challenges, games) and the HTTP API they answer with. `:server` (Ktor, JVM)
// and `:server:workers` (Cloudflare Durable Object, Kotlin/JS) are two hosts for it. No Ktor or Compose here.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.template.codequality)
}

/**
 * `blocked-nicknames.txt` as a Kotlin constant: Kotlin/JS has no classpath to read a resource from, and the list
 * must be the same on both hosts.
 */
val generateBlockedNicknames = tasks.register("generateBlockedNicknames") {
    val source = layout.projectDirectory.file("blocked-nicknames.txt")
    val output = layout.buildDirectory.dir("generated/blockedNicknames")
    inputs.file(source)
    outputs.dir(output)
    doLast {
        val text = source.asFile.readText()
        require("\"\"\"" !in text && "$" !in text) { "blocked-nicknames.txt cannot hold \"\"\" or $" }
        val file = output.get().file("com/goda87/ajedrez/server/BlockedNicknamesText.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            "// Generated from server/core/blocked-nicknames.txt by :server:core:generateBlockedNicknames.\n" +
                "package com.goda87.ajedrez.server\n\n" +
                "internal const val BLOCKED_NICKNAMES_TEXT: String = \"\"\"" + text + "\"\"\"\n",
        )
    }
}

kotlin {
    explicitApi()
    jvm()
    js {
        nodejs {
            // A whole game through the router, on a busy machine, can pass Mocha's default 2 s.
            testTask { useMocha { timeout = "30s" } }
        }
    }

    compilerOptions {
        optIn.add("kotlin.uuid.ExperimentalUuidApi")
        optIn.add("kotlin.io.encoding.ExperimentalEncodingApi")
        optIn.add("kotlin.ExperimentalStdlibApi")
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateBlockedNicknames)
            dependencies {
                api(projects.libs.chess)
                api(projects.libs.apiContract)
                api(libs.kotlinx.serialization.json)
            }
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
            implementation(libs.sqlite.jdbc)
        }
    }
}

sqldelight {
    databases {
        create("ServerDatabase") {
            packageName = "com.goda87.ajedrez.server.db"
            dialect("app.cash.sqldelight:sqlite-3-38-dialect:${libs.versions.sqldelight.get()}")
            // The schema is the sum of the migrations (1.sqm, 2.sqm…), checked at build time.
            srcDirs("src/commonMain/sqldelight")
            deriveSchemaFromMigrations = true
            verifyMigrations = true
        }
    }
}

package com.goda87.ajedrez.credits.presentation

import com.goda87.ajedrez.credits.presentation.resources.Res
import com.goda87.ajedrez.credits.presentation.resources.credits_use_androidx
import com.goda87.ajedrez.credits.presentation.resources.credits_use_compose
import com.goda87.ajedrez.credits.presentation.resources.credits_use_js_joda
import com.goda87.ajedrez.credits.presentation.resources.credits_use_kchesslib
import com.goda87.ajedrez.credits.presentation.resources.credits_use_kotlin
import com.goda87.ajedrez.credits.presentation.resources.credits_use_ktor
import com.goda87.ajedrez.credits.presentation.resources.credits_use_metro
import com.goda87.ajedrez.credits.presentation.resources.credits_use_okhttp
import com.goda87.ajedrez.credits.presentation.resources.credits_use_okio
import com.goda87.ajedrez.credits.presentation.resources.credits_use_openings
import com.goda87.ajedrez.credits.presentation.resources.credits_use_pieces
import com.goda87.ajedrez.credits.presentation.resources.credits_use_puzzles
import com.goda87.ajedrez.credits.presentation.resources.credits_use_slf4j
import com.goda87.ajedrez.credits.presentation.resources.credits_use_stockfish
import com.goda87.ajedrez.credits.presentation.resources.credits_use_stockfish_js
import com.goda87.ajedrez.credits.presentation.resources.credits_use_stockfish_multiplatform
import org.jetbrains.compose.resources.StringResource

/** A license whose full text ships inside the app, in `composeResources/files/licenses/`. */
public enum class License(internal val title: String, internal val textPath: String) {
    GPL_3_0("GNU GPL 3.0", "files/licenses/GPL-3.0.txt"),
    APACHE_2_0("Apache 2.0", "files/licenses/Apache-2.0.txt"),
    CC0_1_0("CC0 1.0", "files/licenses/CC0-1.0.txt"),

    /** BSD texts carry their copyright holders: one file per work. */
    BSD_3_CLAUSE_JS_JODA("BSD 3-Clause", "files/licenses/BSD-3-Clause-js-joda.txt"),

    /** MIT texts carry their copyright holders too. */
    MIT_SLF4J("MIT", "files/licenses/MIT-slf4j.txt"),
}

internal data class Credit(
    val name: String,
    val authors: String,
    val use: StringResource,
    val license: License,
    /** The upstream license when it differs from the bundled text it is compatible with (GPL 2.0+ → 3.0). */
    val licenseName: String = license.title,
    val orLater: Boolean = false,
)

/**
 * Third-party work that ships in the app. Keep it in step with the runtime dependencies: a library or asset added
 * to `gradle/libs.versions.toml` or to `composeResources` needs a line here.
 */
internal val credits: List<Credit> = listOf(
    Credit("Stockfish", "The Stockfish developers", Res.string.credits_use_stockfish, License.GPL_3_0),
    // The web build runs Stockfish compiled to WebAssembly by this project (apps/web-app fetches it from npm).
    Credit("Stockfish.js", "Chess.com, LLC", Res.string.credits_use_stockfish_js, License.GPL_3_0),
    Credit(
        "Stockfish Multiplatform",
        "Axel Levy",
        Res.string.credits_use_stockfish_multiplatform,
        License.GPL_3_0,
    ),
    Credit(
        "cburnett",
        "Colin M.L. Burnett",
        Res.string.credits_use_pieces,
        License.GPL_3_0,
        licenseName = "GNU GPL 2.0",
        orLater = true,
    ),
    Credit("chess-openings", "Lichess and contributors", Res.string.credits_use_openings, License.CC0_1_0),
    Credit("Lichess puzzle database", "Lichess and its players", Res.string.credits_use_puzzles, License.CC0_1_0),
    Credit("kchesslib", "Lukas Kusik and the chesslib authors", Res.string.credits_use_kchesslib, License.APACHE_2_0),
    Credit("Kotlin, kotlinx", "JetBrains", Res.string.credits_use_kotlin, License.APACHE_2_0),
    Credit("Compose Multiplatform", "JetBrains and Google", Res.string.credits_use_compose, License.APACHE_2_0),
    Credit("AndroidX", "Google", Res.string.credits_use_androidx, License.APACHE_2_0),
    Credit("Metro", "Zac Sweers", Res.string.credits_use_metro, License.APACHE_2_0),
    Credit("Ktor", "JetBrains", Res.string.credits_use_ktor, License.APACHE_2_0),
    // Ktor's Android engine and what it brings along.
    Credit("OkHttp", "Square, Inc.", Res.string.credits_use_okhttp, License.APACHE_2_0),
    Credit("Okio", "Square, Inc.", Res.string.credits_use_okio, License.APACHE_2_0),
    Credit("SLF4J", "QOS.ch", Res.string.credits_use_slf4j, License.MIT_SLF4J),
    // Comes with kotlinx-datetime on the web (wasmJs) only.
    Credit(
        "js-joda",
        "Philipp Thürwächter & Pattrick Hüper",
        Res.string.credits_use_js_joda,
        License.BSD_3_CLAUSE_JS_JODA,
    ),
)

/** Where anyone who received the app can get its complete source (GPL-3.0, section 6). */
internal object AppSource {
    const val URL: String = "https://github.com/goda87/ajedrez"
}

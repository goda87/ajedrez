package com.goda87.ajedrez.puzzlepack

import java.io.File
import kotlin.system.exitProcess

/**
 * `puzzle-pack <lichess_db_puzzle.csv[.zst]> <output.tsv> [source description]`
 *
 * Reads the Lichess puzzle database (a `.zst` is decompressed with the `zstd` command) and writes the pack the app
 * bundles. The database itself never goes in the repository; see the tool's README.
 */
fun main(args: Array<String>) {
    if (args.size < 2) {
        System.err.println("usage: puzzle-pack <lichess_db_puzzle.csv[.zst]> <output.tsv> [source description]")
        exitProcess(2)
    }
    val input = File(args[0])
    val output = File(args[1])
    val source = args.getOrElse(2) { input.name }
    val reader = if (input.name.endsWith(".zst")) {
        ProcessBuilder("zstd", "-dc", input.path).start().inputStream.bufferedReader()
    } else {
        input.bufferedReader()
    }
    val pack = reader.useLines { lines -> select(lines.mapNotNull(LichessPuzzle::parse)) }
    output.parentFile?.mkdirs()
    output.bufferedWriter().use { out ->
        out.appendLine("# Lichess puzzle database (CC0, https://database.lichess.org/#puzzles): $source")
        out.appendLine("# ${pack.size} puzzles chosen by tools/puzzle-pack. Columns: id, fen, moves, rating, themes.")
        pack.forEach { out.appendLine(packLine(it)) }
    }
    val themes = Themes.KIDS.associateWith { theme -> pack.count { theme in it.themes } }
    println("Wrote ${pack.size} puzzles (${output.length() / Units.BYTES_PER_KB} KB) to $output")
    println("By theme: $themes")
}

private object Units {
    const val BYTES_PER_KB = 1024
}

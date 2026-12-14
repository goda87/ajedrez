package com.goda87.ajedrez.arena

import com.goda87.ajedrez.engine.StockfishChessEngine
import com.goda87.ajedrez.engine.bots.BotCatalog
import com.goda87.ajedrez.engine.bots.BotFactory
import java.io.File
import java.util.Locale
import kotlin.random.Random
import kotlin.system.exitProcess
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

private object Help {
    const val USAGE = """
Usage:
  match <white> <black> [--games N] [--seed S] [--out FILE]
      Plays N games, alternating colours (<white> has White in the odd ones), and appends one line per game to
      FILE.
  ladder [--games N] [--jobs J] [--dir DIR] [--pairs a:b,c:d]
      Plays the calibration matches (each bot against the next, the anchor against the bots around 1320), J at a
      time, each in its own process (the native Stockfish is one per process), then prints the report.
  rate FILE...
      Prints the Elo estimate and the ladder check for the games in FILE...

Players: the BotCatalog ids, and sf1320 (Stockfish at UCI_Elo 1320, the anchor).
"""
}

fun main(args: Array<String>) {
    val command = args.firstOrNull()
    val options = Options(args.drop(1))
    when (command) {
        "match" -> match(options)
        "ladder" -> ladder(options)
        "rate" -> println(report(options.positional.map(::File).flatMap(::readGames)))
        else -> fail(Help.USAGE)
    }
    // The native engine keeps non-daemon threads alive.
    exitProcess(0)
}

private fun match(options: Options) {
    val (whiteId, blackId) = options.positional.takeIf { it.size == 2 } ?: fail(Help.USAGE)
    val games = options.int("games", Defaults.DEFAULT_GAMES)
    val seed = options.int("seed", 1)
    val out = options.value("out")?.let(::File)
    val factory = BotFactory(StockfishChessEngine(nativeBackend(), Dispatchers.Default), Dispatchers.Default)
    val start = TimeSource.Monotonic.markNow()
    runBlocking {
        repeat(games) { index ->
            val (white, black) = if (index % 2 == 0) whiteId to blackId else blackId to whiteId
            val game = playGame(
                factory.create(Players.require(white), Random(seed * Defaults.SEED_STRIDE + index * 2)),
                factory.create(Players.require(black), Random(seed * Defaults.SEED_STRIDE + index * 2 + 1)),
            )
            val record = GameRecord(white, black, game.whiteScore, game.moves.size)
            out?.appendText(record.toLine() + "\n")
            val progress = "${index + 1}/$games  $white - $black  ${game.resultToken}  ${game.moves.size} plies"
            println("$progress  ${start.elapsedNow()}")
        }
    }
}

private fun ladder(options: Options) {
    val games = options.int("games", Defaults.DEFAULT_GAMES)
    // At least one: on a single-CPU machine half the processors is 0 and nothing would ever start.
    val jobs = options.int("jobs", Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
    val dir = File(options.value("dir") ?: "build/arena").apply { mkdirs() }
    val pairs = options.value("pairs")?.split(',')?.map { it.substringBefore(':') to it.substringAfter(':') }
        ?: Players.calibrationPairs
    pairs.flatMap { listOf(it.first, it.second) }.forEach(Players::require)
    val java = File(System.getProperty("java.home"), "bin/java").path
    val classpath = System.getProperty("java.class.path")
    val queue = ArrayDeque(pairs.withIndex().toList())
    val running = mutableListOf<Process>()
    val files = pairs.map { (a, b) -> File(dir, "$a-vs-$b.tsv") }
    files.forEach { it.delete() }
    while (queue.isNotEmpty() || running.isNotEmpty()) {
        running.removeAll { !it.isAlive }
        if (queue.isNotEmpty() && running.size < jobs) {
            val (index, pair) = queue.removeFirst()
            val log = File(dir, "${pair.first}-vs-${pair.second}.log")
            val command = listOf(
                java,
                "-cp",
                classpath,
                "com.goda87.ajedrez.arena.MainKt",
                "match",
                pair.first,
                pair.second,
                "--games",
                "$games",
                "--seed",
                "${index + 1}",
                "--out",
                files[index].path,
            )
            running += ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log).start()
            println("started ${pair.first} vs ${pair.second} (log: ${log.path})")
        } else {
            Thread.sleep(Defaults.POLL_MILLIS)
        }
    }
    println(report(files.flatMap(::readGames)))
}

private fun readGames(file: File): List<GameRecord> =
    if (file.exists()) file.readLines().mapNotNull(GameRecord::parse) else emptyList()

/** Markdown, to paste into the plan or a PHASE_LOG entry. */
internal fun report(games: List<GameRecord>): String = buildString {
    val elo = fitElo(games, Players.ANCHOR, Players.ANCHOR_ELO)
    val catalog = BotCatalog.all.associate { it.id to it.approxElo }
    appendLine("${games.size} games. Elo anchored at ${Players.ANCHOR} = ${Players.ANCHOR_ELO.toInt()}.")
    appendLine()
    appendLine("| Player | Catalog Elo | Estimated Elo | Games |")
    appendLine("|---|---:|---:|---:|")
    for ((id, rating) in elo.entries.sortedBy { it.value }) {
        val count = games.count { it.white == id || it.black == id }
        appendLine("| $id | ${catalog[id] ?: "—"} | ${rating.toInt()} | $count |")
    }
    appendLine()
    appendLine("| Stronger vs weaker | Score | ± 1 SE | Elo gap | > 65 %? |")
    appendLine("|---|---:|---:|---:|:---:|")
    for ((weaker, stronger) in Players.ladder.zipWithNext()) {
        val h2h = headToHead(games, stronger, weaker)
        if (h2h.games == 0) continue
        val ok = if (h2h.score > Defaults.LADDER_MIN_SCORE) "✅" else "❌"
        appendLine(
            "| $stronger vs $weaker | ${percent(h2h.score)} (${h2h.games}) | ${percent(h2h.standardError)} | " +
                "${h2h.eloDifference.toInt()} | $ok |",
        )
    }
}

private fun percent(value: Double) = String.format(Locale.ROOT, "%.0f %%", value * Defaults.PERCENT)

private class Options(args: List<String>) {
    val positional = mutableListOf<String>()
    private val named = mutableMapOf<String, String>()

    init {
        var i = 0
        while (i < args.size) {
            val arg = args[i]
            if (arg.startsWith("--")) {
                named[arg.removePrefix("--")] = args.getOrNull(i + 1) ?: fail("Missing value for $arg")
                i += 2
            } else {
                positional += arg
                i++
            }
        }
    }

    fun value(name: String): String? = named[name]

    fun int(name: String, default: Int): Int = named[name]?.let { it.toIntOrNull() ?: fail("--$name: not a number") }
        ?: default
}

private fun fail(message: String): Nothing {
    System.err.println(message.trimIndent())
    exitProcess(1)
}

private object Defaults {
    const val DEFAULT_GAMES = 40
    const val SEED_STRIDE = 100_000
    const val POLL_MILLIS = 500L
    const val LADDER_MIN_SCORE = 0.65
    const val PERCENT = 100
}

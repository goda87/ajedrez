package com.goda87.ajedrez.arena

import com.goda87.ajedrez.engine.bots.BotCatalog
import com.goda87.ajedrez.engine.bots.BotStrategy

/** Who can play in the arena: every catalog bot, plus Stockfish limited to its minimum `UCI_Elo` as the anchor. */
internal object Players {
    const val ANCHOR = "sf1320"
    const val ANCHOR_ELO = 1_320.0
    private const val ANCHOR_MOVE_TIME_MILLIS = 500L

    val strategies: Map<String, BotStrategy> =
        BotCatalog.all.associate { it.id to it.strategy } +
            (ANCHOR to BotStrategy.StockfishElo(ANCHOR_ELO.toInt(), ANCHOR_MOVE_TIME_MILLIS))

    /** The catalog ladder, weakest first. */
    val ladder: List<String> = BotCatalog.all.map { it.id }

    fun require(id: String): BotStrategy = requireNotNull(strategies[id]) {
        "Unknown player '$id'. Known: ${strategies.keys.joinToString()}"
    }

    /**
     * The matches that calibrate the ladder: each bot against the next one, and the anchor against the bots
     * around its strength, which ties the Elo scale to Stockfish's.
     */
    val calibrationPairs: List<Pair<String, String>> =
        ladder.zipWithNext() + listOf("fox", "wolf", "bear", "eagle").map { it to ANCHOR }
}

package com.goda87.ajedrez.engine.bots

/**
 * One character of the bot gallery. Names, avatars and lines are UI and live in the play feature, keyed by [id];
 * [approxElo] is calibrated in `tools/bot-arena` (plan 02, task 2.4) and only indicative.
 */
public data class BotProfile(
    val id: String,
    val approxElo: Int,
    val strategy: BotStrategy,
    /** How long the bot pretends to think, so it never answers instantly. */
    val thinkTimeMillis: LongRange,
)

/** The bot ladder, weakest first. Ids are stored in saved games: never rename one. */
public object BotCatalog {
    public val all: List<BotProfile> = listOf(
        BotProfile("ant", 100, BotStrategy.Kotlin(0, false, 0, 1.0), 600L..1_500L),
        BotProfile("rabbit", 350, BotStrategy.Kotlin(1, false, 250, 0.35), 700L..1_800L),
        BotProfile("cat", 650, BotStrategy.Kotlin(1, true, 200, 0.3), 800L..2_000L),
        BotProfile("owl", 1_000, BotStrategy.Kotlin(2, false, 90, 0.12), 900L..2_200L),
        BotProfile("fox", 1_250, BotStrategy.Kotlin(2, true, 80, 0.11), 1_000L..2_500L),
        BotProfile("wolf", 1_450, BotStrategy.SampledStockfish(6, 4, 120.0, 0.06), 1_000L..2_500L),
        BotProfile("bear", 1_700, BotStrategy.StockfishElo(1_800, 400), 1_000L..2_500L),
        BotProfile("eagle", 1_900, BotStrategy.StockfishElo(2_150, 500), 1_000L..2_500L),
        BotProfile("lion", 2_150, BotStrategy.StockfishElo(2_550, 600), 1_000L..2_500L),
        BotProfile("dragon", 2_350, BotStrategy.StockfishElo(2_800, 800), 1_000L..2_500L),
        BotProfile("robot", 3_000, BotStrategy.StockfishElo(null, 1_000), 1_000L..2_000L),
    )

    public fun byId(id: String): BotProfile? = all.firstOrNull { it.id == id }
}

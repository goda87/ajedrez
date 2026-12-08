package com.goda87.ajedrez.engine.bots

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.coroutines.DefaultDispatcher
import com.goda87.ajedrez.engine.ChessEngine
import dev.zacsweers.metro.Inject
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Builds the [ChessBot] for a [BotStrategy]. The Kotlin bots search on [dispatcher], off the main thread. */
@Inject
public class BotFactory(
    private val engine: ChessEngine,
    @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) {
    public fun create(strategy: BotStrategy, random: Random = Random.Default): ChessBot {
        val bot = when (strategy) {
            is BotStrategy.Kotlin -> KotlinBot(strategy, random)
            is BotStrategy.SampledStockfish -> SampledStockfishBot(engine, strategy, random)
            is BotStrategy.StockfishElo -> StockfishEloBot(engine, strategy)
        }
        return OnDispatcher(bot, dispatcher)
    }

    private class OnDispatcher(private val bot: ChessBot, private val dispatcher: CoroutineDispatcher) : ChessBot {
        override suspend fun chooseMove(game: Game): Move = withContext(dispatcher) { bot.chooseMove(game) }
    }
}

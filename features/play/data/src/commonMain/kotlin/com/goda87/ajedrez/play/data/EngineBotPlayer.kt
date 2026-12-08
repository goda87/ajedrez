package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.engine.bots.BotCatalog
import com.goda87.ajedrez.engine.bots.BotFactory
import com.goda87.ajedrez.engine.bots.BotProfile
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.play.domain.BotInfo
import com.goda87.ajedrez.play.domain.BotPlayer
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlin.random.Random
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** [BotPlayer] on top of `libs/engine`'s catalog and bots. */
@Inject
@ContributesBinding(AppScope::class)
internal class EngineBotPlayer(
    private val factory: BotFactory,
    private val logger: Logger,
) : BotPlayer {
    internal var random: Random = Random.Default
    internal var timeSource: TimeSource = TimeSource.Monotonic

    override val bots: List<BotInfo> = BotCatalog.all.map { BotInfo(it.id, it.approxElo) }

    override suspend fun chooseMove(botId: String, game: Game): Move {
        val started = timeSource.markNow()
        val profile = BotCatalog.byId(botId) ?: BotCatalog.all.first().also {
            logger.warn(TAG, "Unknown bot '$botId', playing as '${it.id}'")
        }
        val move = try {
            factory.create(profile.strategy, random).chooseMove(game)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            // An engine crash must not freeze the child's game: the weakest bot always has an answer.
            logger.error(TAG, "Bot '${profile.id}' failed, falling back to the simplest bot", error)
            factory.create(BotCatalog.all.first().strategy, random).chooseMove(game)
        }
        delay(thinkTime(profile) - started.elapsedNow().inWholeMilliseconds)
        return move
    }

    private fun thinkTime(profile: BotProfile): Long = random.nextLong(
        profile.thinkTimeMillis.first,
        profile.thinkTimeMillis.last + 1,
    )

    private companion object {
        const val TAG = "EngineBotPlayer"
    }
}

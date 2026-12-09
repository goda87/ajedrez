package com.goda87.ajedrez.play.domain

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

/** How a game against a bot ended, for the person. */
public enum class BotOutcome { WIN, DRAW, LOSS }

/** The person's games against one bot. */
public data class BotRecord(val wins: Int = 0, val draws: Int = 0, val losses: Int = 0) {
    val beaten: Boolean get() = wins > 0

    public operator fun plus(outcome: BotOutcome): BotRecord = add(outcome, 1)

    public operator fun minus(outcome: BotOutcome): BotRecord = add(outcome, -1)

    private fun add(outcome: BotOutcome, count: Int) = when (outcome) {
        BotOutcome.WIN -> copy(wins = (wins + count).coerceAtLeast(0))
        BotOutcome.DRAW -> copy(draws = (draws + count).coerceAtLeast(0))
        BotOutcome.LOSS -> copy(losses = (losses + count).coerceAtLeast(0))
    }
}

/** The active profile's results against each bot, by bot id. */
public interface BotResultsRepository {
    public val records: StateFlow<Map<String, BotRecord>>

    /** Counts [outcome] against [botId]; [replacing] is a result of the same game counted before, taken back. */
    public suspend fun record(botId: String, outcome: BotOutcome, replacing: BotOutcome? = null)
}

/** The person's result in a finished game against a bot; `null` while it goes on or against a person. */
public val LocalGame.botOutcome: BotOutcome?
    get() {
        val bot = opponent as? Opponent.Bot ?: return null
        val result = game.result ?: return null
        return when (result.winner) {
            null -> BotOutcome.DRAW
            bot.humanSide -> BotOutcome.WIN
            else -> BotOutcome.LOSS
        }
    }

/** Whether the game against a bot ended with a result that is not counted yet. */
public val LocalGame.hasUncountedResult: Boolean
    get() = botOutcome.let { it != null && it != countedOutcome }

/**
 * Counts the result of the current game against its bot, once. Taking moves back and finishing the game again
 * replaces the earlier result instead of adding another one: the last ending counts, so a child who undoes a
 * loss and then wins sees the win, and nobody farms wins by undoing a mate.
 */
@Inject
public class RecordBotResultUseCase(
    private val repository: LocalGameRepository,
    private val results: BotResultsRepository,
) {
    public suspend operator fun invoke() {
        val before = repository.current.value
        val bot = before.opponent as? Opponent.Bot ?: return
        val outcome = before.botOutcome
        if (outcome == null || outcome == before.countedOutcome) return
        results.record(bot.botId, outcome, replacing = before.countedOutcome)
        val now = repository.current.value
        // A new game may have started meanwhile; the result is counted all the same, only the mark is moot.
        if (now.game === before.game) repository.save(now.copy(countedOutcome = outcome))
    }
}

/** The bots with the active profile's results, and the bot to try next. */
public data class BotProgress(
    val records: Map<String, BotRecord> = emptyMap(),
    /** The weakest bot not beaten yet; `null` once every bot is beaten. */
    val nextBotId: String? = null,
)

@Inject
public class ObserveBotProgressUseCase(
    private val bots: BotPlayer,
    private val results: BotResultsRepository,
) {
    public operator fun invoke(): Flow<BotProgress> = results.records.map { records ->
        BotProgress(records, bots.bots.firstOrNull { records[it.id]?.beaten != true }?.id)
    }
}

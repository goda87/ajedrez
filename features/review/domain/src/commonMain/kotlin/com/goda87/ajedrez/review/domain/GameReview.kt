package com.goda87.ajedrez.review.domain

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.coach.AnalysisSettings
import com.goda87.ajedrez.coach.GameAnalysis
import com.goda87.ajedrez.coach.GameAnalyzer
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.MoveVerdict
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow

/** Finished analyses, by the game's content key: analysing a game again gives the same result, so do it once. */
public interface ReviewRepository {
    public suspend fun cached(gameKey: String): GameAnalysis?

    public suspend fun save(gameKey: String, analysis: GameAnalysis)
}

public sealed interface AnalysisProgress {
    /** [done] of [total] positions evaluated. */
    public data class Running(val done: Int, val total: Int) : AnalysisProgress {
        val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
    }

    public data class Done(val analysis: GameAnalysis) : AnalysisProgress
}

/**
 * The analysis of [Game]: from the cache if it was reviewed before, else move by move with the engine (plan 3.4),
 * reporting progress, and then cached.
 */
@Inject
public class AnalyseGameUseCase(
    private val repository: ReviewRepository,
    private val analyzer: GameAnalyzer,
) {
    public operator fun invoke(
        gameKey: String,
        game: Game,
        settings: AnalysisSettings = AnalysisSettings(),
    ): Flow<AnalysisProgress> = channelFlow {
        val cached = repository.cached(gameKey)?.takeIf { it.verdicts.size == game.moves.size }
        if (cached != null) {
            send(AnalysisProgress.Done(cached))
            return@channelFlow
        }
        send(AnalysisProgress.Running(0, game.positions.size))
        val analysis = analyzer.analyse(game, settings) { done, total ->
            trySend(AnalysisProgress.Running(done, total))
        }
        // The result first: whatever happens to the cache, the analysis just made is shown.
        send(AnalysisProgress.Done(analysis))
        repository.save(gameKey, analysis)
    }
}

/** The moves worth going back to. */
public object KeyMoments {
    public const val COUNT: Int = 3

    /**
     * The indices (in [GameAnalysis.verdicts]) of the [COUNT] costliest slips of [sides], at least inaccuracies, in
     * the order they were played.
     */
    public fun of(analysis: GameAnalysis, sides: Set<Side>): List<Int> = analysis.verdicts
        .withIndex()
        .filter { (index, verdict) ->
            analysis.moverOf(index) in sides && verdict.classification >= MoveClass.INACCURACY
        }
        .sortedByDescending { it.value.loss }
        .take(COUNT)
        .map { it.index }
        .sorted()
}

/** "Reintentar este momento": a retry solves the moment if the engine rates it excellent or better. */
public val MoveVerdict.solvesMoment: Boolean get() = classification <= MoveClass.EXCELLENT

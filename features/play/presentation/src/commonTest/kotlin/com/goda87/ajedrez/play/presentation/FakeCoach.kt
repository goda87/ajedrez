package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.coach.Coach
import com.goda87.ajedrez.coach.GameAnalyzer
import com.goda87.ajedrez.coach.PositionEvaluator
import com.goda87.ajedrez.engine.ChessEngine
import com.goda87.ajedrez.engine.EngineLine
import com.goda87.ajedrez.engine.EngineScore
import com.goda87.ajedrez.engine.SearchLimits
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.CoachSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow

/** The active player's settings in [settings]; other profiles' in [byProfile] (children's defaults otherwise). */
class FakeCoachSettings(initial: CoachSettings = CoachSettings.forAdult) : CoachSettingsRepository {
    override val settings = MutableStateFlow(initial)
    val byProfile = mutableMapOf<String, CoachSettings>()

    override suspend fun save(settings: CoachSettings) {
        this.settings.value = settings
    }

    override suspend fun settingsOf(profileId: String): CoachSettings = byProfile[profileId] ?: CoachSettings.forChild
}

/**
 * Analyses as scripted by FEN: [lines] gives the best move (UCI) and its score in centipawns for the side to move.
 * Unscripted positions score 0 with their first legal move.
 */
class ScriptedEngine(private val lines: Map<String, Pair<String, Int>> = emptyMap()) : ChessEngine {
    override suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int?): Move = error("not used")

    override suspend fun analyse(position: Position, limits: SearchLimits, lines: Int): List<EngineLine> {
        val (uci, cp) = this.lines[position.fen] ?: (position.legalMoves.first().uci to 0)
        return listOf(EngineLine(listOf(requireNotNull(Move.parseUci(uci))), EngineScore.Centipawns(cp), depth = 12))
    }
}

fun coachWith(engine: ChessEngine): Coach {
    val evaluator = PositionEvaluator(engine)
    return Coach(GameAnalyzer(evaluator), evaluator)
}

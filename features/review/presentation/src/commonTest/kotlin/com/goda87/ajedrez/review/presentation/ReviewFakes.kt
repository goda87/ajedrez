package com.goda87.ajedrez.review.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.coach.GameAnalysis
import com.goda87.ajedrez.engine.ChessEngine
import com.goda87.ajedrez.engine.EngineLine
import com.goda87.ajedrez.engine.EngineScore
import com.goda87.ajedrez.engine.SearchLimits
import com.goda87.ajedrez.play.domain.ArchivedGame
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.LocalGameRepository
import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.SaveProfileResult
import com.goda87.ajedrez.review.domain.ReviewRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeLocalGames(current: LocalGame = LocalGame(), var archive: List<ArchivedGame> = emptyList()) :
    LocalGameRepository {
    override val current = MutableStateFlow(current)

    override suspend fun update(transform: (LocalGame) -> LocalGame) {
        current.value = transform(current.value)
    }

    override suspend fun archived(): List<ArchivedGame> = archive

    override suspend fun archive(game: ArchivedGame) {
        archive = listOf(game) + archive
    }
}

/** One child, "ana", who is playing. */
class OneProfile : ProfileRepository {
    override val profiles = MutableStateFlow(
        listOf(PlayerProfile(ProfileId("ana"), "Ana", ProfileAvatar.KNIGHT, ProfileColor.BLUE, ProfileKind.CHILD)),
    )
    override val activeProfileId = MutableStateFlow<ProfileId?>(ProfileId("ana"))
    override val askingWhoPlays = MutableStateFlow(false)

    override suspend fun add(
        draft: ProfileDraft,
        problem: (List<PlayerProfile>) -> NicknameProblem?,
        beforeFirst: suspend (ProfileId) -> Unit,
    ): SaveProfileResult = unused()

    override suspend fun update(profile: PlayerProfile) = unused()

    override suspend fun remove(id: ProfileId) = unused()

    override suspend fun setActive(id: ProfileId) = unused()

    override fun askWhoPlays() = unused()

    override suspend fun reorder(ids: List<ProfileId>) = unused()

    private fun unused(): Nothing = error("Not used by the review")
}

class FakeReviewRepository : ReviewRepository {
    val saved = mutableMapOf<String, GameAnalysis>()

    override suspend fun cached(gameKey: String): GameAnalysis? = saved[gameKey]

    override suspend fun save(gameKey: String, analysis: GameAnalysis) {
        saved[gameKey] = analysis
    }
}

/**
 * Analyses as scripted by FEN: the best move (UCI) and its score in centipawns for the side to move. Unscripted
 * positions score 0 with their first legal move. Counts the searches.
 */
class ScriptedEngine(private val lines: Map<String, Pair<String, Int>> = emptyMap()) : ChessEngine {
    var searches = 0

    override suspend fun bestMove(game: Game, limits: SearchLimits, elo: Int?): Move = error("not used")

    override suspend fun analyse(position: Position, limits: SearchLimits, lines: Int): List<EngineLine> {
        searches++
        val (uci, cp) = this.lines[position.fen] ?: (position.legalMoves.first().uci to 0)
        return listOf(EngineLine(listOf(requireNotNull(Move.parseUci(uci))), EngineScore.Centipawns(cp), depth = 12))
    }
}

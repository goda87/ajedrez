package com.goda87.ajedrez.review.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.play.domain.ListArchivedGamesUseCase
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.domain.contentKey
import com.goda87.ajedrez.profiles.domain.ObserveActiveProfileUseCase
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first

/** A game the review can open. [isCurrent]: the game on the board of "Jugar", not archived yet. */
internal data class ReviewableGame(
    val key: String,
    val game: Game,
    val players: Players,
    val isCurrent: Boolean = false,
    /** Whose eyes the review looks through: the side the active player played. */
    val perspective: Side = Side.WHITE,
)

/** The sides people played, not bots: the ones whose mistakes are worth going back to. */
internal val Players.humanSides: Set<Side>
    // A bot has a name and never a profile; a guest has neither.
    get() = Side.entries.filter { profileOf(it) != null || of(it) == null }.toSet()

/** The active player's games: the finished game on the board of "Jugar" first, then the archive. */
@Inject
internal class ReviewableGames(
    private val observeLocalGame: ObserveLocalGameUseCase,
    private val listArchived: ListArchivedGamesUseCase,
    private val observeActiveProfile: ObserveActiveProfileUseCase,
) {
    suspend fun all(): List<ReviewableGame> {
        val active = activeProfile()
        val current = observeLocalGame().value
            .takeIf { it.game.isOver && it.game.moves.isNotEmpty() }
            ?.let { reviewable(it.game, it.players, active, isCurrent = true) }
        val archived = listArchived()
            .filter { it.game.moves.isNotEmpty() }
            .map { reviewable(it.game, it.players, active) }
        return (listOfNotNull(current) + archived).distinctBy { it.key }
    }

    /** The game named [key], on the board (even unfinished) or in the archive. */
    suspend fun find(key: String): ReviewableGame? {
        val active = activeProfile()
        val current = observeLocalGame().value
        if (current.game.contentKey == key) return reviewable(current.game, current.players, active, isCurrent = true)
        return listArchived().firstOrNull { it.game.contentKey == key }?.let { reviewable(it.game, it.players, active) }
    }

    private suspend fun activeProfile(): String? = observeActiveProfile().first()?.id?.value

    private fun reviewable(game: Game, players: Players, active: String?, isCurrent: Boolean = false) = ReviewableGame(
        key = game.contentKey,
        game = game,
        players = players,
        isCurrent = isCurrent,
        perspective = Side.entries.firstOrNull { active != null && players.profileOf(it) == active }
            ?: players.humanSides.singleOrNull()
            ?: Side.WHITE,
    )
}

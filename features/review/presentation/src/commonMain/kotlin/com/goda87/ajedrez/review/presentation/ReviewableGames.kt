package com.goda87.ajedrez.review.presentation

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.play.domain.ListArchivedGamesUseCase
import com.goda87.ajedrez.play.domain.ObserveLocalGameUseCase
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.domain.contentKey
import com.goda87.ajedrez.profiles.domain.ObserveActiveProfileUseCase
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first

/**
 * A game the review can open. [key]: its moves (`contentKey`), which name its analysis. [id]: the moves and who played
 * them, which name it in the list: two games with the same moves against different opponents are two games.
 * [isCurrent]: the game on the board of "Jugar", not archived yet.
 */
internal data class ReviewableGame(
    val key: String,
    val game: Game,
    val players: Players,
    /** The sides people played, not bots: the ones whose mistakes are worth going back to. */
    val humanSides: Set<Side> = Side.entries.toSet(),
    val isCurrent: Boolean = false,
    /** Whose eyes the review looks through: the side the active player played. */
    val perspective: Side = Side.WHITE,
) {
    val id: String
        get() = listOf(
            key,
            players.white,
            players.black,
            players.whiteProfile,
            players.blackProfile,
            Side.entries.toSet() - humanSides,
        ).joinToString("|")
}

/**
 * For games archived before the bot's side was recorded: a bot has a name and never a profile, a guest has neither.
 * A rematch used to drop the child's profile too, so when that finds no person at all, both sides are reviewed:
 * better a bot's slip among the key moments than a child told they made none.
 */
private val Players.guessedHumanSides: Set<Side>
    get() = Side.entries.filter { profileOf(it) != null || of(it) == null }.toSet()
        .ifEmpty { Side.entries.toSet() }

/** The active player's games: the finished game on the board of "Jugar" first, then the archive. */
@Inject
internal class ReviewableGames(
    private val observeLocalGame: ObserveLocalGameUseCase,
    private val listArchived: ListArchivedGamesUseCase,
    private val observeActiveProfile: ObserveActiveProfileUseCase,
) {
    suspend fun all(): List<ReviewableGame> {
        val active = activeProfile()
        val current = currentGame(active).takeIf { it.game.isOver && it.game.moves.isNotEmpty() }
        val archived = archivedGames(active).filter { it.game.moves.isNotEmpty() }
        return (listOfNotNull(current) + archived).distinctBy { it.id }
    }

    /**
     * The game named [id] (a [ReviewableGame.id]), on the board (even unfinished) or in the archive. A bare
     * `contentKey`, as "Jugar" links its current game, names the first game with those moves.
     */
    suspend fun find(id: String): ReviewableGame? {
        val active = activeProfile()
        val current = currentGame(active)
        if (current.id == id || current.key == id) return current
        val archived = archivedGames(active)
        return archived.firstOrNull { it.id == id } ?: archived.firstOrNull { it.key == id }
    }

    private suspend fun activeProfile(): String? = observeActiveProfile().first()?.id?.value

    private fun currentGame(active: String?): ReviewableGame {
        val local = observeLocalGame().value
        val humans = when (val opponent = local.opponent) {
            is Opponent.Bot -> setOf(opponent.humanSide)
            Opponent.Human -> Side.entries.toSet()
        }
        return reviewable(local.game, local.players, humans, active, isCurrent = true)
    }

    private suspend fun archivedGames(active: String?): List<ReviewableGame> = listArchived().map {
        val humans = it.botSide?.let { bot -> setOf(bot.opposite) } ?: it.players.guessedHumanSides
        reviewable(it.game, it.players, humans, active)
    }

    private fun reviewable(
        game: Game,
        players: Players,
        humanSides: Set<Side>,
        active: String?,
        isCurrent: Boolean = false,
    ) = ReviewableGame(
        key = game.contentKey,
        game = game,
        players = players,
        humanSides = humanSides,
        isCurrent = isCurrent,
        perspective = Side.entries.firstOrNull { active != null && players.profileOf(it) == active }
            ?: humanSides.singleOrNull()
            ?: Side.WHITE,
    )
}

package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Side
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.StateFlow

/** When the coach stops the game to ask "¿Seguro?" after a move. */
public enum class CoachWarnings {
    /** Mistakes, blunders and missed wins. */
    ALWAYS,

    /** Only blunders: the default, so the game keeps flowing. */
    BLUNDERS,
    NEVER,
}

/**
 * How much the coach helps a player (plan 3.3): the active player against a bot, and each player with a profile in
 * a two-player game. Stored per profile; a profile that never changed them gets [forChild] or [forAdult].
 */
public data class CoachSettings(
    val enabled: Boolean,
    val warnings: CoachWarnings = CoachWarnings.BLUNDERS,
    /** Red arrows to our pieces the opponent could win. Off by default: they say a lot on every move. */
    val showThreats: Boolean = false,
) {
    public companion object {
        public val forChild: CoachSettings = CoachSettings(enabled = true)

        /** Adults who turn the coach on still get no warnings until they ask for them. */
        public val forAdult: CoachSettings = CoachSettings(enabled = false, warnings = CoachWarnings.NEVER)
    }
}

/** The active profile's coach settings; follows the active profile. */
public interface CoachSettingsRepository {
    public val settings: StateFlow<CoachSettings>

    public suspend fun save(settings: CoachSettings)

    /** Any profile's settings (`ProfileId.value`), for the other player of a two-player game. */
    public suspend fun settingsOf(profileId: String): CoachSettings
}

@Inject
public class ObserveCoachSettingsUseCase(private val repository: CoachSettingsRepository) {
    public operator fun invoke(): StateFlow<CoachSettings> = repository.settings
}

@Inject
public class UpdateCoachSettingsUseCase(private val repository: CoachSettingsRepository) {
    public suspend operator fun invoke(change: (CoachSettings) -> CoachSettings) {
        repository.save(change(repository.settings.value))
    }
}

/**
 * The sides the coach helps in [game], with each one's settings (only those with the coach on):
 * - against a bot, the person's side, with the active player's settings ([active]);
 * - in a two-player game, every side played by a profile, with that profile's settings. Guests get no coach.
 */
@Inject
public class ResolveCoachedSidesUseCase(private val repository: CoachSettingsRepository) {
    public suspend operator fun invoke(game: LocalGame, active: CoachSettings): Map<Side, CoachSettings> {
        val sides = when (val opponent = game.opponent) {
            is Opponent.Bot -> mapOf(opponent.humanSide to active)

            Opponent.Human -> Side.entries.mapNotNull { side ->
                game.players.profileOf(side)?.let { profile -> side to repository.settingsOf(profile) }
            }.toMap()
        }
        return sides.filterValues { it.enabled }
    }
}

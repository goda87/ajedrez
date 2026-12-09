package com.goda87.ajedrez.play.domain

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
 * How much the coach helps the active player in games against a bot (plan 3.3). Stored per profile; a profile that
 * never changed them gets [forChild] or [forAdult].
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

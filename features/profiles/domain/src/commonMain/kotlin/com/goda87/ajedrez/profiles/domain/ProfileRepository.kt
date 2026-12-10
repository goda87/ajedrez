package com.goda87.ajedrez.profiles.domain

import kotlinx.coroutines.flow.StateFlow

/** The profiles on this device, which one is playing, and whether to ask. */
public interface ProfileRepository {
    /** In the order the family arranged them. */
    public val profiles: StateFlow<List<PlayerProfile>>

    /** Whose data the app shows; `null` only while there are no profiles. Kept across restarts. */
    public val activeProfileId: StateFlow<ProfileId?>

    /**
     * Whether the app should ask "who is playing?" before showing anything. True at start-up when there is more
     * than one profile, and after [askWhoPlays]; picking someone with [setActive] answers it.
     */
    public val askingWhoPlays: StateFlow<Boolean>

    /**
     * Adds a profile, unless [problem] finds one with the profiles there are at that moment: the check and the
     * addition are one step, so two quick taps cannot create the same nickname twice. When the profile is the first
     * one, [beforeFirst] runs before anyone can see it (the data played before profiles existed must be its own by
     * the time the app shows it); the first profile is also the active one.
     */
    public suspend fun add(
        draft: ProfileDraft,
        problem: (List<PlayerProfile>) -> NicknameProblem? = { null },
        beforeFirst: suspend (ProfileId) -> Unit = {},
    ): SaveProfileResult

    public suspend fun update(profile: PlayerProfile)

    public suspend fun remove(id: ProfileId)

    public suspend fun setActive(id: ProfileId)

    public fun askWhoPlays()

    /** [ids] in their new order; it must contain exactly the current ids. */
    public suspend fun reorder(ids: List<ProfileId>)
}

/**
 * A feature that keeps data per profile (the game in progress, puzzle rating…). Contributed with
 * `@ContributesIntoSet(AppScope::class)` so that deleting a profile deletes its data everywhere.
 */
public interface ProfileDataOwner {
    /** Hands the data saved before profiles existed (under unscoped keys) to the first profile. */
    public suspend fun adoptUnownedData(id: ProfileId)

    public suspend fun deleteDataOf(id: ProfileId)
}

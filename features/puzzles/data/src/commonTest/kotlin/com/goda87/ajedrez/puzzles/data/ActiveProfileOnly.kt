package com.goda87.ajedrez.puzzles.data

import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.SaveProfileResult
import kotlinx.coroutines.flow.MutableStateFlow

/** The puzzle repository only reads which profile is active. */
class ActiveProfileOnly(active: ProfileId?) : ProfileRepository {
    override val profiles = MutableStateFlow(emptyList<PlayerProfile>())
    override val activeProfileId = MutableStateFlow(active)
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

    private fun unused(): Nothing = error("Not used by the puzzles feature")
}

package com.goda87.ajedrez.profiles.presentation

import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDataOwner
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.SaveProfileResult
import kotlinx.coroutines.flow.MutableStateFlow

class FakeProfileRepository(vararg initial: PlayerProfile) : ProfileRepository {
    override val profiles = MutableStateFlow(initial.toList())
    override val activeProfileId = MutableStateFlow(initial.firstOrNull()?.id)
    override val askingWhoPlays = MutableStateFlow(initial.size > 1)
    private var nextId = 1

    override suspend fun add(
        draft: ProfileDraft,
        problem: (List<PlayerProfile>) -> NicknameProblem?,
        beforeFirst: suspend (ProfileId) -> Unit,
    ): SaveProfileResult {
        problem(profiles.value)?.let { return SaveProfileResult.Invalid(it) }
        val profile = PlayerProfile(ProfileId("p${nextId++}"), draft.nickname, draft.avatar, draft.color, draft.kind)
        if (profiles.value.isEmpty()) beforeFirst(profile.id)
        profiles.value += profile
        if (activeProfileId.value == null) activeProfileId.value = profile.id
        return SaveProfileResult.Saved(profile)
    }

    override suspend fun update(profile: PlayerProfile) {
        profiles.value = profiles.value.map { if (it.id == profile.id) profile else it }
    }

    override suspend fun remove(id: ProfileId) {
        profiles.value = profiles.value.filter { it.id != id }
    }

    override suspend fun setActive(id: ProfileId) {
        activeProfileId.value = id
        askingWhoPlays.value = false
    }

    override fun askWhoPlays() {
        askingWhoPlays.value = true
    }

    override suspend fun reorder(ids: List<ProfileId>) {
        profiles.value = ids.map { id -> profiles.value.first { it.id == id } }
    }
}

class RecordingDataOwner : ProfileDataOwner {
    val adopted = mutableListOf<ProfileId>()
    val deleted = mutableListOf<ProfileId>()

    override suspend fun adoptUnownedData(id: ProfileId) {
        adopted += id
    }

    override suspend fun deleteDataOf(id: ProfileId) {
        deleted += id
    }
}

fun profile(id: String, nickname: String = id) =
    PlayerProfile(ProfileId(id), nickname, ProfileAvatar.KNIGHT, ProfileColor.BLUE, ProfileKind.CHILD)

package com.goda87.ajedrez.profiles.domain

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

public enum class NicknameProblem { EMPTY, TOO_LONG, TAKEN }

public sealed interface SaveProfileResult {
    public data class Saved(val profile: PlayerProfile) : SaveProfileResult

    public data class Invalid(val problem: NicknameProblem) : SaveProfileResult
}

public object Nickname {
    /** Fits under an avatar and in a PGN tag. */
    public const val MAX_LENGTH: Int = 16

    /** Trimmed, with inner runs of spaces collapsed: "  Ana  M " is "Ana M". */
    public fun normalize(raw: String): String = raw.trim().split(Regex("\\s+")).joinToString(" ")

    internal fun problem(nickname: String, others: List<PlayerProfile>): NicknameProblem? = when {
        nickname.isEmpty() -> NicknameProblem.EMPTY
        nickname.length > MAX_LENGTH -> NicknameProblem.TOO_LONG
        others.any { it.nickname.equals(nickname, ignoreCase = true) } -> NicknameProblem.TAKEN
        else -> null
    }
}

@Inject
public class ObserveProfilesUseCase(private val repository: ProfileRepository) {
    public operator fun invoke(): StateFlow<List<PlayerProfile>> = repository.profiles
}

@Inject
public class ObserveActiveProfileUseCase(private val repository: ProfileRepository) {
    public operator fun invoke(): Flow<PlayerProfile?> =
        combine(repository.profiles, repository.activeProfileId) { profiles, id -> profiles.find { it.id == id } }
}

@Inject
public class ObserveAskingWhoPlaysUseCase(private val repository: ProfileRepository) {
    public operator fun invoke(): StateFlow<Boolean> = repository.askingWhoPlays
}

/**
 * Creates a profile. The first one also inherits whatever was played before profiles existed, and becomes the
 * active one.
 */
@Inject
public class CreateProfileUseCase(
    private val repository: ProfileRepository,
    private val dataOwners: Set<ProfileDataOwner>,
) {
    public suspend operator fun invoke(draft: ProfileDraft): SaveProfileResult {
        val nickname = Nickname.normalize(draft.nickname)
        val result = repository.add(
            draft.copy(nickname = nickname),
            problem = { existing -> Nickname.problem(nickname, existing) },
            beforeFirst = { id -> dataOwners.forEach { it.adoptUnownedData(id) } },
        )
        // The first profile is active already; this also answers "who is playing?".
        if (result is SaveProfileResult.Saved && repository.profiles.value.size == 1) {
            repository.setActive(result.profile.id)
        }
        return result
    }
}

@Inject
public class UpdateProfileUseCase(private val repository: ProfileRepository) {
    public suspend operator fun invoke(id: ProfileId, draft: ProfileDraft): SaveProfileResult {
        val nickname = Nickname.normalize(draft.nickname)
        val others = repository.profiles.value.filter { it.id != id }
        Nickname.problem(nickname, others)?.let { return SaveProfileResult.Invalid(it) }
        val profile = PlayerProfile(id, nickname, draft.avatar, draft.color, draft.kind)
        repository.update(profile)
        return SaveProfileResult.Saved(profile)
    }
}

/**
 * Deletes a profile with all its data. The last profile cannot be deleted (someone has to play); deleting the
 * active one hands the device to the first remaining profile.
 */
@Inject
public class DeleteProfileUseCase(
    private val repository: ProfileRepository,
    private val dataOwners: Set<ProfileDataOwner>,
) {
    /** `false` if [id] is the last profile (or unknown), and nothing was deleted. */
    public suspend operator fun invoke(id: ProfileId): Boolean {
        val profiles = repository.profiles.value
        if (profiles.size <= 1 || profiles.none { it.id == id }) return false
        if (repository.activeProfileId.value == id) repository.setActive(profiles.first { it.id != id }.id)
        repository.remove(id)
        dataOwners.forEach { it.deleteDataOf(id) }
        return true
    }
}

@Inject
public class SelectProfileUseCase(private val repository: ProfileRepository) {
    public suspend operator fun invoke(id: ProfileId): Unit = repository.setActive(id)
}

@Inject
public class AskWhoPlaysUseCase(private val repository: ProfileRepository) {
    public operator fun invoke(): Unit = repository.askWhoPlays()
}

/** Moves a profile one place up ([offset] −1) or down (+1); out of range does nothing. */
@Inject
public class MoveProfileUseCase(private val repository: ProfileRepository) {
    public suspend operator fun invoke(id: ProfileId, offset: Int) {
        val ids = repository.profiles.value.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + offset
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        repository.reorder(ids)
    }
}

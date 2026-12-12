package com.goda87.ajedrez.account.data

import com.goda87.ajedrez.apiclient.OnlineSessions
import com.goda87.ajedrez.profiles.domain.ProfileDataOwner
import com.goda87.ajedrez.profiles.domain.ProfileId
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

/**
 * A player deleted on this device loses their link to the online child (the online profile and its session stay:
 * erasing it from the server is the adult's separate choice in "Cuenta online").
 */
@Inject
@ContributesIntoSet(AppScope::class)
public class UnlinkDeletedPlayers(private val sessions: OnlineSessions) : ProfileDataOwner {
    override suspend fun adoptUnownedData(id: ProfileId): Unit = Unit

    override suspend fun deleteDataOf(id: ProfileId) {
        sessions.unlink(id.value)
    }
}

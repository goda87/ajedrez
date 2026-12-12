package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.parental.ParentalResetListener
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

/**
 * "He olvidado el PIN" signs this device out of the online account: whoever reset the PIN may not be the adult.
 * Next to [OnlineSessions] so the rule holds whatever screens exist. The gate is already closed by then, so the
 * sessions are only forgotten here; the family's adult can revoke them on the server from another device.
 */
@Inject
@ContributesIntoSet(AppScope::class)
public class ForgetSessionsOnParentalReset(private val sessions: OnlineSessions) : ParentalResetListener {
    override suspend fun onParentalReset() {
        sessions.clear()
    }
}

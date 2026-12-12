package com.goda87.ajedrez.account.presentation

import com.goda87.ajedrez.parental.ParentalGate
import com.goda87.ajedrez.parental.UnlockReason
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The adult's PIN, once for all the account screens (account, redeem, link) and only while one of them is on
 * screen: leaving them — another tab, the device handed to a child — locks the account again. Screens report
 * [shown] / [hidden]; an account screen restored after the app was killed asks again too.
 */
@Inject
@SingleIn(AppScope::class)
internal class AccountLock(private val gate: ParentalGate) {
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()
    private val asking = Mutex()
    private var visible = 0

    fun shown() {
        visible++
    }

    fun hidden() {
        visible = (visible - 1).coerceAtLeast(0)
        if (visible == 0) _unlocked.value = false
    }

    /** `true` once the adult gave the PIN (now or before, while still on the account screens). */
    suspend fun unlock(): Boolean = asking.withLock {
        if (!_unlocked.value) _unlocked.value = gate.requestUnlock(UnlockReason.ONLINE_ACCOUNT)
        _unlocked.value
    }
}

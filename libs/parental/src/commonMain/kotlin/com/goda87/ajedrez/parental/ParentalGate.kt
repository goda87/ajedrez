package com.goda87.ajedrez.parental

import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.ExposeImplBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.Multibinds
import dev.zacsweers.metro.SingleIn
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Whether this device may reach the backend at all (ADR-0008). Closed on a new install ("solo offline") and only
 * opened by an adult through [ParentalGate]. `libs/api-client` refuses every request while it is closed.
 */
public interface OnlineAccessGate {
    public val isOpen: StateFlow<Boolean>
}

/** The stored "solo offline" setting. Change it only after [ParentalGate.requestUnlock]. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@ExposeImplBinding
public class OnlineAccess(private val store: KeyValueStore) : OnlineAccessGate {
    private val _isOpen = MutableStateFlow(store.getString(Keys.ONLINE) == "true")
    override val isOpen: StateFlow<Boolean> = _isOpen.asStateFlow()

    public fun setOpen(open: Boolean) {
        store.putString(Keys.ONLINE, open.toString())
        _isOpen.value = open
    }
}

/** Why the adult is asked: the dialog says it. */
public enum class UnlockReason {
    ONLINE_SETTING,
    CHANGE_PIN,
    EXTERNAL_LINK,

    /** Opening the family's online account: joining, devices, children's profiles. */
    ONLINE_ACCOUNT,
}

/**
 * Asks for the adult's PIN before something only an adult may do (ADR-0008): change "solo offline", change the
 * PIN, open an external link… The first time, it asks the adult to create the PIN instead.
 */
public interface ParentalGate {
    /** `true` once the adult entered the right PIN (or created one); `false` if cancelled or reset. */
    public suspend fun requestUnlock(reason: UnlockReason): Boolean

    /** Asks for the current PIN, then a new one. */
    public suspend fun changePin(): Boolean
}

/** Something done when the adult resets a forgotten PIN; online features sign the device out here. */
public fun interface ParentalResetListener {
    public suspend fun onParentalReset()
}

/** What the dialog shows. */
public data class PinRequest(
    val reason: UnlockReason,
    val mode: PinMode,
    val error: PinError? = null,
    /** The adult tapped "He olvidado el PIN" and is asked to confirm the reset. */
    val confirmingReset: Boolean = false,
)

public enum class PinMode {
    /** Type the PIN. */
    VERIFY,

    /** Choose a new PIN, typed twice. */
    CREATE,
}

public sealed interface PinError {
    public data class Wrong(val triesLeft: Int) : PinError

    public data class Locked(val until: Instant) : PinError

    public data object TooShort : PinError

    public data object Mismatch : PinError
}

/**
 * The gate's state machine. [request] is what the dialog draws (see `ParentalGateHost`); the dialog answers with
 * [submit], [cancel], [forgot] and [confirmReset]. One request at a time.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@ExposeImplBinding
public class ParentalGateController(
    private val pin: ParentalPin,
    private val online: OnlineAccess,
    private val resetListeners: Set<ParentalResetListener>,
) : ParentalGate {
    private val _request = MutableStateFlow<PinRequest?>(null)
    public val request: StateFlow<PinRequest?> = _request.asStateFlow()

    private val oneAtATime = Mutex()
    private var answer: CompletableDeferred<Boolean>? = null

    override suspend fun requestUnlock(reason: UnlockReason): Boolean = oneAtATime.withLock {
        ask(PinRequest(reason, if (pin.isSet.value) PinMode.VERIFY else PinMode.CREATE))
    }

    override suspend fun changePin(): Boolean = oneAtATime.withLock {
        val wasSet = pin.isSet.value
        if (!ask(PinRequest(UnlockReason.CHANGE_PIN, if (wasSet) PinMode.VERIFY else PinMode.CREATE))) return false
        // A PIN just created is the new one already.
        !wasSet || ask(PinRequest(UnlockReason.CHANGE_PIN, PinMode.CREATE))
    }

    private suspend fun ask(request: PinRequest): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        answer = deferred
        _request.value = request
        return try {
            deferred.await()
        } finally {
            _request.value = null
            answer = null
        }
    }

    /** [confirmation] is the second entry when creating. */
    public suspend fun submit(entry: String, confirmation: String = entry) {
        val current = _request.value ?: return
        when (current.mode) {
            PinMode.CREATE -> when {
                !ParentalPin.isValid(entry) -> {
                    _request.update { it?.copy(error = PinError.TooShort) }
                }

                entry != confirmation -> {
                    _request.update { it?.copy(error = PinError.Mismatch) }
                }

                else -> {
                    pin.set(entry)
                    answer?.complete(true)
                }
            }

            PinMode.VERIFY -> when (val check = pin.check(entry)) {
                PinCheck.Right -> answer?.complete(true)
                is PinCheck.Wrong -> _request.update { it?.copy(error = PinError.Wrong(check.triesLeft)) }
                is PinCheck.Locked -> _request.update { it?.copy(error = PinError.Locked(check.until)) }
            }
        }
    }

    public fun cancel() {
        answer?.complete(false)
    }

    /** "He olvidado el PIN": first ask to confirm. */
    public fun forgot() {
        _request.update { it?.copy(confirmingReset = true) }
    }

    public fun keepPin() {
        _request.update { it?.copy(confirmingReset = false) }
    }

    /**
     * Resetting only makes the app stricter (ADR-0008): the PIN goes, the device goes back to "solo offline", and
     * online features sign it out. The request is answered `false`.
     */
    public suspend fun confirmReset() {
        pin.clear()
        online.setOpen(false)
        resetListeners.forEach { it.onParentalReset() }
        answer?.complete(false)
    }
}

/** No online feature yet: the reset listeners may be none. */
@ContributesTo(AppScope::class)
public interface ParentalResetListenersModule {
    @Multibinds(allowEmpty = true)
    public val parentalResetListeners: Set<ParentalResetListener>
}

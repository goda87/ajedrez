package com.goda87.ajedrez.parental

import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.ExposeImplBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.Multibinds
import dev.zacsweers.metro.SingleIn
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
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

    /** Deleting a local profile wipes a child's games, puzzles, lessons and medals. */
    DELETE_PROFILE,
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
    /**
     * Asked whenever a PIN is created without an old one to prove adulthood: on a new install, and after
     * "He olvidado el PIN". Without it a child could reset the PIN and create their own (App Store Kids category).
     */
    val challenge: AdultChallenge? = null,
)

/** A multiplication an adult solves at a glance and a young child does not: "¿Cuánto es 14 × 7?". */
public data class AdultChallenge(val left: Int, val right: Int) {
    val answer: Int get() = left * right

    internal companion object {
        // Two digits by one digit past the times tables children learn by heart: 12–19 × 6–9.
        private val LEFT = 12 until 20
        private val RIGHT = 6 until 10

        /** A new one, never [previous] again: the dialog clears the answer only when the challenge changes. */
        fun random(previous: AdultChallenge? = null, random: Random = Random.Default): AdultChallenge =
            generateSequence { AdultChallenge(LEFT.random(random), RIGHT.random(random)) }.first { it != previous }
    }
}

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

    /** The [AdultChallenge] answer was wrong; a new challenge comes with it. */
    public data object WrongChallenge : PinError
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
    private val logger: Logger,
) : ParentalGate {
    private val _request = MutableStateFlow<PinRequest?>(null)
    public val request: StateFlow<PinRequest?> = _request.asStateFlow()

    private val oneAtATime = Mutex()

    // A double tap on "Aceptar" while PBKDF2 runs must not count as two wrong tries.
    private val submitting = Mutex()
    private var answer: CompletableDeferred<Boolean>? = null

    override suspend fun requestUnlock(reason: UnlockReason): Boolean = oneAtATime.withLock {
        ask(if (pin.isSet.value) PinRequest(reason, PinMode.VERIFY) else firstPin(reason))
    }

    override suspend fun changePin(): Boolean = oneAtATime.withLock {
        val wasSet = pin.isSet.value
        val first = if (wasSet) {
            PinRequest(
                UnlockReason.CHANGE_PIN,
                PinMode.VERIFY,
            )
        } else {
            firstPin(UnlockReason.CHANGE_PIN)
        }
        if (!ask(first)) return false
        // A PIN just created is the new one already. After the old PIN was verified, no challenge is needed.
        !wasSet || ask(PinRequest(UnlockReason.CHANGE_PIN, PinMode.CREATE))
    }

    private fun firstPin(reason: UnlockReason) = PinRequest(reason, PinMode.CREATE, challenge = AdultChallenge.random())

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

    /** [confirmation] is the second entry when creating; [challengeAnswer] answers [PinRequest.challenge]. */
    public suspend fun submit(entry: String, confirmation: String = entry, challengeAnswer: String = "") {
        if (!submitting.tryLock()) return
        try {
            check(entry, confirmation, challengeAnswer)
        } finally {
            submitting.unlock()
        }
    }

    private suspend fun check(entry: String, confirmation: String, challengeAnswer: String) {
        val current = _request.value ?: return
        when (current.mode) {
            PinMode.CREATE -> when {
                current.challenge != null && challengeAnswer.trim().toIntOrNull() != current.challenge.answer -> {
                    _request.update {
                        it?.copy(error = PinError.WrongChallenge, challenge = AdultChallenge.random(current.challenge))
                    }
                }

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
        // A double tap resets once: the listeners sign the device out, and doing it twice at once helps nobody.
        if (!submitting.tryLock()) return
        try {
            pin.clear()
            online.setOpen(false)
            // One listener failing must not leave the others (signing the device out) undone.
            resetListeners.forEach { listener ->
                try {
                    listener.onParentalReset()
                } catch (e: CancellationException) {
                    throw e
                } catch (
                    @Suppress("TooGenericExceptionCaught") e: Exception,
                ) {
                    logger.error(TAG, "A parental reset listener failed", e)
                }
            }
        } finally {
            submitting.unlock()
            answer?.complete(false)
        }
    }
}

private const val TAG = "ParentalGate"

/** No online feature yet: the reset listeners may be none. */
@ContributesTo(AppScope::class)
public interface ParentalResetListenersModule {
    @Multibinds(allowEmpty = true)
    public val parentalResetListeners: Set<ParentalResetListener>
}

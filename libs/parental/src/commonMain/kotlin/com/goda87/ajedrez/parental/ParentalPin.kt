package com.goda87.ajedrez.parental

import com.goda87.ajedrez.coroutines.DefaultDispatcher
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The time now, for the lock-out; a fake one in tests. */
public fun interface ParentalClock {
    public fun now(): Instant
}

@Inject
@ContributesBinding(AppScope::class)
internal class SystemParentalClock : ParentalClock {
    override fun now(): Instant = Clock.System.now()
}

/** The answer to a PIN. */
public sealed interface PinCheck {
    public data object Right : PinCheck

    /** Wrong; [triesLeft] before the lock-out starts (0 once it has). */
    public data class Wrong(val triesLeft: Int) : PinCheck

    /** Too many wrong tries: no PIN is even checked until [until]. */
    public data class Locked(val until: Instant) : PinCheck
}

@Serializable
internal data class StoredPin(val salt: String, val hash: String, val iterations: Int)

@Serializable
internal data class StoredLock(val failures: Int = 0, val lockedUntil: Long = 0)

/**
 * The adult's PIN or password (ADR-0008), device-wide. Only a PBKDF2-HMAC-SHA256 hash with a random salt is kept.
 * After [FREE_TRIES] wrong tries every further one locks the gate for longer: 30 s, 2 min, 10 min, then 1 h.
 */
@Inject
@SingleIn(AppScope::class)
public class ParentalPin(
    private val store: KeyValueStore,
    private val clock: ParentalClock,
    @DefaultDispatcher private val dispatcher: CoroutineDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val oneAtATime = Mutex()
    private val _isSet = MutableStateFlow(stored() != null)

    /** Whether an adult has created a PIN on this device. */
    public val isSet: StateFlow<Boolean> = _isSet.asStateFlow()

    /** [pin] must be at least [MIN_LENGTH] characters: digits or a password. */
    public suspend fun set(pin: String): Unit = oneAtATime.withLock {
        require(isValid(pin)) { "A PIN needs at least $MIN_LENGTH characters" }
        val salt = Random.nextBytes(SALT_BYTES)
        val hash = withContext(dispatcher) { derive(pin, salt, ITERATIONS) }
        store.putString(Keys.PIN, json.encodeToString(StoredPin(salt.toHex(), hash.toHex(), ITERATIONS)))
        store.remove(Keys.LOCK)
        _isSet.value = true
    }

    /** One check at a time: two quick taps must not both read the same count of wrong tries. */
    public suspend fun check(pin: String): PinCheck = oneAtATime.withLock {
        val saved = stored() ?: return PinCheck.Wrong(FREE_TRIES)
        val lock = lock()
        val now = clock.now()
        if (lock.lockedUntil > now.toEpochMilliseconds()) {
            return PinCheck.Locked(Instant.fromEpochMilliseconds(lock.lockedUntil))
        }
        val hash = withContext(dispatcher) { derive(pin, saved.salt.fromHex(), saved.iterations) }
        if (hash.contentEquals(saved.hash.fromHex())) {
            store.remove(Keys.LOCK)
            return PinCheck.Right
        }
        val failures = lock.failures + 1
        val wait = lockOut(failures)
        val until = if (wait == null) 0L else (now + wait).toEpochMilliseconds()
        store.putString(Keys.LOCK, json.encodeToString(StoredLock(failures, until)))
        if (wait ==
            null
        ) {
            PinCheck.Wrong(FREE_TRIES - failures)
        } else {
            PinCheck.Locked(Instant.fromEpochMilliseconds(until))
        }
    }

    /** "He olvidado el PIN": forgets it, and any lock-out with it. */
    public fun clear() {
        store.remove(Keys.PIN)
        store.remove(Keys.LOCK)
        _isSet.value = false
    }

    private fun stored(): StoredPin? = store.getString(Keys.PIN)?.let {
        runCatching { json.decodeFromString<StoredPin>(it) }.getOrNull()
    }

    private fun lock(): StoredLock =
        store.getString(Keys.LOCK)?.let { runCatching { json.decodeFromString<StoredLock>(it) }.getOrNull() }
            ?: StoredLock()

    public companion object {
        public const val MIN_LENGTH: Int = 4
        public const val FREE_TRIES: Int = 5

        /** ~55 ms on a desktop JVM, a few times more on wasm; stored with each hash, so they can change later. */
        internal const val ITERATIONS = 30_000
        private const val SALT_BYTES = 16

        public fun isValid(pin: String): Boolean = pin.length >= MIN_LENGTH

        /** The wait after the [failures]-th wrong try, or `null` while tries are still free. */
        internal fun lockOut(failures: Int): Duration? = when {
            failures < FREE_TRIES -> null
            failures == FREE_TRIES -> 30.seconds
            failures == FREE_TRIES + 1 -> 2.minutes
            failures == FREE_TRIES + 2 -> 10.minutes
            else -> 1.hours
        }

        internal fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray =
            Pbkdf2.sha256(pin.encodeToByteArray(), salt, iterations)
    }
}

/** Device-wide keys of the parental control. */
internal object Keys {
    const val PIN = "parental.pin"
    const val LOCK = "parental.lock"
    const val ONLINE = "parental.online"
}

private fun ByteArray.toHex(): String = joinToString("") { it.toUByte().toString(HEX).padStart(2, '0') }

private fun String.fromHex(): ByteArray = chunked(2).map { it.toInt(HEX).toByte() }.toByteArray()

private const val HEX = 16

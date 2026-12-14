package com.goda87.ajedrez.storage

/**
 * Web: the origin's `localStorage`, keys prefixed to stay clear of anything else on the page.
 *
 * `localStorage` can refuse to work: reading it throws `SecurityError` in sandboxed iframes or with storage
 * blocked, and writing throws `QuotaExceededError` when full (and in old Safari private mode). The app must still
 * start, so a failing storage degrades to memory for the session instead of leaving a blank page.
 */
public class LocalStorageStore(private val prefix: String = "ajedrez.") : KeyValueStore {
    private val storage: Storage? = guarded { localStorage.also { it.getItem(prefix + PROBE) } }

    /** Values `localStorage` would not take; they shadow it until the page is closed. */
    private val memory = mutableMapOf<String, String>()

    override fun getString(key: String): String? = memory[key] ?: storage?.let { guarded { it.getItem(prefix + key) } }

    override fun putString(key: String, value: String) {
        val stored = storage?.let { guarded { it.setItem(prefix + key, value) } } != null
        if (stored) memory.remove(key) else memory[key] = value
    }

    override fun remove(key: String) {
        memory.remove(key)
        storage?.let { guarded { it.removeItem(prefix + key) } }
    }

    private companion object {
        const val PROBE = "probe"
    }
}

/** Kotlin/Wasm surfaces DOM exceptions as `JsException`; any of them means "storage unavailable". */
@Suppress("TooGenericExceptionCaught", "SwallowedException")
private inline fun <T> guarded(block: () -> T): T? = try {
    block()
} catch (e: Throwable) {
    null
}

/** The subset of the DOM `Storage` interface we use; declared here to avoid a `kotlinx-browser` dependency. */
private external interface Storage : JsAny {
    fun getItem(key: String): String?

    fun setItem(key: String, value: String)

    fun removeItem(key: String)
}

private external val localStorage: Storage

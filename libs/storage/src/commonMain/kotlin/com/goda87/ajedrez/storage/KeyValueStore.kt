package com.goda87.ajedrez.storage

/**
 * Small, synchronous, persistent string storage (settings, saved games — kilobytes, not megabytes). Call it
 * from an IO dispatcher. Implementations: `SharedPreferencesStore` (Android), `UserDefaultsStore` (iOS),
 * `PropertiesFileStore` (desktop), `LocalStorageStore` (web), [InMemoryKeyValueStore] (tests, previews).
 */
public interface KeyValueStore {
    public fun getString(key: String): String?

    public fun putString(key: String, value: String)

    public fun remove(key: String)
}

/** Non-persistent store for tests and previews. */
public class InMemoryKeyValueStore(initial: Map<String, String> = emptyMap()) : KeyValueStore {
    private val values = initial.toMutableMap()

    override fun getString(key: String): String? = values[key]

    override fun putString(key: String, value: String) {
        values[key] = value
    }

    override fun remove(key: String) {
        values.remove(key)
    }
}

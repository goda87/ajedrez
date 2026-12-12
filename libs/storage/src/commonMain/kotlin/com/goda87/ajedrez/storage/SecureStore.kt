package com.goda87.ajedrez.storage

/**
 * Where secrets live: the online sessions' tokens (plan 5.4). A separate type from [KeyValueStore] so a token can
 * never land in plain settings by mistake. Each shell provides the strongest store its platform has:
 * `KeystoreSecureStore` (Android, encrypted with a key in the Android Keystore), `KeychainStore` (iOS),
 * `PrivateFileSecureStore` (desktop, a file only its user can read) and `BrowserSecureStore` (web: the browser
 * has nothing better than its own storage; a token is per device and the adult can revoke it).
 * Call it from an IO dispatcher.
 */
public interface SecureStore {
    public fun getString(key: String): String?

    public fun putString(key: String, value: String)

    public fun remove(key: String)
}

/** Non-persistent store for tests and previews. */
public class InMemorySecureStore : SecureStore {
    private val values = mutableMapOf<String, String>()

    override fun getString(key: String): String? = values[key]

    override fun putString(key: String, value: String) {
        values[key] = value
    }

    override fun remove(key: String) {
        values.remove(key)
    }
}

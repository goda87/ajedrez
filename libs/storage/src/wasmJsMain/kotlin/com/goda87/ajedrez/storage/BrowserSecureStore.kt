package com.goda87.ajedrez.storage

/**
 * Web: browsers offer a page nothing safer than its origin's storage, so tokens go to `localStorage` under their
 * own prefix. What limits the harm instead: a token is per device, carries no personal data, and the family's
 * adult can revoke it from any other device (docs/SAFETY_PRIVACY.md).
 */
public class BrowserSecureStore : SecureStore {
    private val store = LocalStorageStore(prefix = "ajedrez.secure.")

    override fun getString(key: String): String? = store.getString(key)

    override fun putString(key: String, value: String): Unit = store.putString(key, value)

    override fun remove(key: String): Unit = store.remove(key)
}

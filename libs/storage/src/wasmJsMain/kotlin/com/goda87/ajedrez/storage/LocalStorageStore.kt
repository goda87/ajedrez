package com.goda87.ajedrez.storage

/** Web: the origin's `localStorage`, keys prefixed to stay clear of anything else on the page. */
public class LocalStorageStore(private val prefix: String = "ajedrez.") : KeyValueStore {
    override fun getString(key: String): String? = localStorage.getItem(prefix + key)

    override fun putString(key: String, value: String) {
        localStorage.setItem(prefix + key, value)
    }

    override fun remove(key: String) {
        localStorage.removeItem(prefix + key)
    }
}

/** The subset of the DOM `Storage` interface we use; declared here to avoid a `kotlinx-browser` dependency. */
private external interface Storage : JsAny {
    fun getItem(key: String): String?

    fun setItem(key: String, value: String)

    fun removeItem(key: String)
}

private external val localStorage: Storage

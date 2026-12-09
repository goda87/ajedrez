package com.goda87.ajedrez.storage

import android.content.Context

/** Android: one private `SharedPreferences` file. */
public class SharedPreferencesStore(context: Context, name: String = "ajedrez") : KeyValueStore {
    private val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    override fun getString(key: String): String? = preferences.getString(key, null)

    override fun putString(key: String, value: String) {
        preferences.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        preferences.edit().remove(key).apply()
    }
}

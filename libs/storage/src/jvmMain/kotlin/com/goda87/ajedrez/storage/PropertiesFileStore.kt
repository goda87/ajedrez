package com.goda87.ajedrez.storage

import java.io.File
import java.util.Properties

/**
 * Desktop: a `.properties` file, rewritten atomically on every change. `java.util.prefs` is avoided because it
 * caps values at 8 KB, too little for a saved game list.
 */
public class PropertiesFileStore(
    private val file: File,
    /** Runs on the temporary file before it replaces [file] (e.g. to restrict its permissions). */
    private val onWrite: (File) -> Unit = {},
) : KeyValueStore {
    private val lock = Any()
    private val properties = Properties().apply {
        if (file.isFile) file.inputStream().use(::load)
    }

    override fun getString(key: String): String? = synchronized(lock) { properties.getProperty(key) }

    override fun putString(key: String, value: String): Unit = update { properties.setProperty(key, value) }

    override fun remove(key: String): Unit = update { properties.remove(key) }

    private fun update(change: () -> Unit) = synchronized(lock) {
        change()
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.outputStream().use { properties.store(it, null) }
        onWrite(tmp)
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    public companion object {
        /** `~/.ajedrez/store.properties`. */
        public fun default(): PropertiesFileStore =
            PropertiesFileStore(File(System.getProperty("user.home"), ".ajedrez/store.properties"))
    }
}

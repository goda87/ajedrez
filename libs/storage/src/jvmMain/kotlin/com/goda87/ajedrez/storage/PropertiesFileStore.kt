package com.goda87.ajedrez.storage

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

/**
 * Desktop: a `.properties` file, rewritten atomically on every change. `java.util.prefs` is avoided because it
 * caps values at 8 KB, too little for a saved game list.
 */
public class PropertiesFileStore(
    private val file: File,
    /** Creates the empty temporary file before anything is written to it (e.g. readable only by its owner). */
    private val createTemp: (File) -> Unit = {},
) : KeyValueStore {
    private val lock = Any()
    private val properties = Properties().apply {
        if (file.isFile) file.inputStream().use(::load)
    }

    override fun getString(key: String): String? = synchronized(lock) { properties.getProperty(key) }

    override fun putString(key: String, value: String): Unit = update { properties.setProperty(key, value) }

    override fun remove(key: String): Unit = update { properties.remove(key) }

    private fun update(change: () -> Unit): Unit = synchronized(lock) {
        change()
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.delete()
        createTemp(tmp)
        tmp.outputStream().use { properties.store(it, null) }
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        Unit
    }

    public companion object {
        /** `~/.ajedrez/store.properties`. */
        public fun default(): PropertiesFileStore =
            PropertiesFileStore(File(System.getProperty("user.home"), ".ajedrez/store.properties"))
    }
}

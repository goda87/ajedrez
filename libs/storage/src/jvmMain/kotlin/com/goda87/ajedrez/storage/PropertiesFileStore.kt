package com.goda87.ajedrez.storage

import java.io.File
import java.io.IOException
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
    private val properties = load(file)

    override fun getString(key: String): String? = synchronized(lock) { properties.getProperty(key) }

    override fun putString(key: String, value: String): Unit = update { setProperty(key, value) }

    override fun remove(key: String): Unit = update { remove(key) }

    /** The change is written to a copy first: memory only changes once the disk has it. */
    private fun update(change: Properties.() -> Unit): Unit = synchronized(lock) {
        val next = (properties.clone() as Properties).apply(change)
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.delete()
        createTemp(tmp)
        tmp.outputStream().use { next.store(it, null) }
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        properties.clear()
        properties.putAll(next)
    }

    public companion object {
        /**
         * A file that no longer parses (a crash mid-write before atomic moves, a hand edit) must not stop the app
         * from starting: it is set aside as `.corrupt` and the app starts empty.
         */
        private fun load(file: File): Properties = try {
            Properties().apply { if (file.isFile) file.inputStream().use(::load) }
        } catch (_: IllegalArgumentException) {
            setAside(file)
        } catch (_: IOException) {
            setAside(file)
        }

        private fun setAside(file: File): Properties {
            file.renameTo(File(file.path + ".corrupt"))
            return Properties()
        }

        /** `~/.ajedrez/store.properties`. */
        public fun default(): PropertiesFileStore =
            PropertiesFileStore(File(System.getProperty("user.home"), ".ajedrez/store.properties"))
    }
}

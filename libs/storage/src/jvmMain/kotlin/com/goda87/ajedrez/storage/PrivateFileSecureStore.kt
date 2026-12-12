package com.goda87.ajedrez.storage

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/**
 * Desktop: a properties file only its user may read (`rw-------` where the file system has POSIX permissions;
 * on Windows the user's profile folder is already private). The JVM has no portable access to the system
 * keychain without native libraries.
 */
public class PrivateFileSecureStore(file: File) : SecureStore {
    private val store = PropertiesFileStore(file, createTemp = ::createPrivate)

    override fun getString(key: String): String? = store.getString(key)

    override fun putString(key: String, value: String): Unit = store.putString(key, value)

    override fun remove(key: String): Unit = store.remove(key)

    /** Owner-only from its first byte: no window where the tokens sit in a file others can read. */
    private fun createPrivate(file: File) {
        try {
            Files.createFile(
                file.toPath(),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")),
            )
        } catch (_: UnsupportedOperationException) {
            // Windows: no POSIX permissions; the user's profile folder is private already.
            file.createNewFile()
        }
    }

    public companion object {
        /** `~/.ajedrez/secure.properties`. */
        public fun default(): PrivateFileSecureStore =
            PrivateFileSecureStore(File(System.getProperty("user.home"), ".ajedrez/secure.properties"))
    }
}

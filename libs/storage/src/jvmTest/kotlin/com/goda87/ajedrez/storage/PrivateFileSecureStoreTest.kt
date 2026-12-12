package com.goda87.ajedrez.storage

import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class PrivateFileSecureStoreTest {
    @Test
    fun tokensLiveInAFileOnlyItsOwnerCanRead() {
        val file = createTempDirectory().resolve("secure.properties").toFile()
        val store = PrivateFileSecureStore(file)
        store.putString("online.sessions", "secret")
        assertEquals("secret", PrivateFileSecureStore(file).getString("online.sessions"))
        val permissions = runCatching { PosixFilePermissions.toString(Files.getPosixFilePermissions(file.toPath())) }
        permissions.onSuccess { assertEquals("rw-------", it) }
        store.putString("online.sessions", "again")
        assertEquals("again", PrivateFileSecureStore(file).getString("online.sessions"), "rewrites replace the file")
    }
}

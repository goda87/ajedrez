package com.goda87.ajedrez.storage

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PropertiesFileStoreTest {
    @Test
    fun persistsAcrossInstances() {
        val file = File(createTempDirectory().toFile(), "nested/store.properties")
        val long = "x".repeat(20_000)
        PropertiesFileStore(file).apply {
            putString("game", long)
            putString("theme", "DARK")
            remove("theme")
        }
        val reopened = PropertiesFileStore(file)
        assertEquals(long, reopened.getString("game"))
        assertNull(reopened.getString("theme"))
    }
}

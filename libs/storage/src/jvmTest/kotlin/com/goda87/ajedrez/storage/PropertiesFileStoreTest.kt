package com.goda87.ajedrez.storage

import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    @Test
    fun aCorruptFileIsSetAsideInsteadOfStoppingTheApp() {
        val file = File(createTempDirectory().toFile(), "store.properties")
        file.writeText("game=\\uZZZZ\n")
        val store = PropertiesFileStore(file)
        assertNull(store.getString("game"))
        assertTrue(File(file.path + ".corrupt").isFile)
        store.putString("theme", "DARK")
        assertEquals("DARK", PropertiesFileStore(file).getString("theme"))
    }

    @Test
    fun aFailedWriteLeavesMemoryAsTheDiskHasIt() {
        val file = File(createTempDirectory().toFile(), "store.properties")
        var failing = false
        val store = PropertiesFileStore(file, createTemp = { if (failing) throw IOException("disk full") })
        store.putString("theme", "LIGHT")
        failing = true
        assertFailsWith<IOException> { store.putString("theme", "DARK") }
        assertEquals("LIGHT", store.getString("theme"))
    }
}

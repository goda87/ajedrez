package com.goda87.ajedrez.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InMemoryKeyValueStoreTest {
    @Test
    fun storesAndRemovesValues() {
        val store = InMemoryKeyValueStore(mapOf("a" to "1"))
        assertEquals("1", store.getString("a"))
        store.putString("b", "2")
        assertEquals("2", store.getString("b"))
        store.remove("a")
        assertNull(store.getString("a"))
    }
}

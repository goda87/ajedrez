package com.goda87.ajedrez.home.domain

/** The contract `data` implements and `presentation` consumes. Failures are thrown, not returned as null. */
public interface ItemsRepository {
    /** All items; served from memory unless [forceRefresh] is set or nothing was loaded yet. */
    public suspend fun getItems(forceRefresh: Boolean = false): List<Item>

    public suspend fun getItem(id: Long): Item
}

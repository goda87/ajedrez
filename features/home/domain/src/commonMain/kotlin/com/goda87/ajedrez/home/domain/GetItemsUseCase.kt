package com.goda87.ajedrez.home.domain

import dev.zacsweers.metro.Inject

/** One action, one use case. Business rules that span repositories belong here, not in the ViewModel. */
@Inject
public class GetItemsUseCase(private val repository: ItemsRepository) {
    public suspend operator fun invoke(forceRefresh: Boolean = false): List<Item> =
        repository.getItems(forceRefresh).sortedBy { it.title.lowercase() }
}

package com.goda87.ajedrez.home.presentation.list

import com.goda87.ajedrez.home.domain.Item

internal sealed interface HomeUiState {
    data object Loading : HomeUiState

    data object Error : HomeUiState

    data object Empty : HomeUiState

    data class Content(
        val items: List<ItemUi>,
        val isRefreshing: Boolean = false,
    ) : HomeUiState
}

/** UI model: only what the row renders, already formatted. */
internal data class ItemUi(
    val id: Long,
    val title: String,
    val summary: String,
)

internal fun Item.toUi(): ItemUi = ItemUi(
    id = id,
    title = title,
    summary = body.lineSequence().first(),
)

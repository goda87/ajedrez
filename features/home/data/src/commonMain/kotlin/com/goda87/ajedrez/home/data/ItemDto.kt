package com.goda87.ajedrez.home.data

import com.goda87.ajedrez.home.domain.Item
import kotlinx.serialization.Serializable

/** Wire format. Never leaves this module: [toDomain] at the repository boundary. */
@Serializable
internal data class ItemDto(
    val id: Long,
    val title: String,
    val body: String,
)

internal fun ItemDto.toDomain(): Item = Item(
    id = id,
    title = title.replaceFirstChar(Char::uppercaseChar),
    body = body,
)

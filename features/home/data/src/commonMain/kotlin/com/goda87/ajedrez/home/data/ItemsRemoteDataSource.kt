package com.goda87.ajedrez.home.data

import dev.zacsweers.metro.Inject
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get

/** HTTP calls only — no caching, no mapping. Paths are relative to `APP_API_BASE_URL`. */
@Inject
internal class ItemsRemoteDataSource(private val httpClient: HttpClient) {
    suspend fun fetchItems(): List<ItemDto> = httpClient.get("posts").body()

    suspend fun fetchItem(id: Long): ItemDto = httpClient.get("posts/$id").body()
}

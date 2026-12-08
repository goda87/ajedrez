package com.goda87.ajedrez.home.domain

import dev.zacsweers.metro.Inject

@Inject
public class GetItemUseCase(private val repository: ItemsRepository) {
    public suspend operator fun invoke(id: Long): Item = repository.getItem(id)
}

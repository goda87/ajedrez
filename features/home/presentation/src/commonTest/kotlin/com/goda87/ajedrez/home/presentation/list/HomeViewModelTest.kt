package com.goda87.ajedrez.home.presentation.list

import app.cash.turbine.test
import com.goda87.ajedrez.home.domain.GetItemsUseCase
import com.goda87.ajedrez.home.domain.Item
import com.goda87.ajedrez.home.domain.ItemsRepository
import com.goda87.ajedrez.logging.NoOpLogger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class HomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeItemsRepository()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadsItemsSortedByTitle() = runTest(dispatcher) {
        repository.items = listOf(Item(1, "Banana", "b"), Item(2, "apple", "a"))

        HomeViewModel(GetItemsUseCase(repository), NoOpLogger).state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            val content = awaitItem() as HomeUiState.Content
            assertEquals(listOf("apple", "Banana"), content.items.map { it.title })
        }
    }

    @Test
    fun noItemsIsEmpty() = runTest(dispatcher) {
        repository.items = emptyList()

        HomeViewModel(GetItemsUseCase(repository), NoOpLogger).state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(HomeUiState.Empty, awaitItem())
        }
    }

    @Test
    fun aFailureIsAnErrorAndRetryRecovers() = runTest(dispatcher) {
        repository.failure = IllegalStateException("offline")
        val viewModel = HomeViewModel(GetItemsUseCase(repository), NoOpLogger)

        viewModel.state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(HomeUiState.Error, awaitItem())

            repository.failure = null
            repository.items = listOf(Item(1, "Only", "o"))
            viewModel.retry()

            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(1, (awaitItem() as HomeUiState.Content).items.size)
        }
    }
}

/** Fakes over mocks: mocking libraries do not run on Kotlin/Native or wasm, a fake runs everywhere. */
private class FakeItemsRepository : ItemsRepository {
    var items: List<Item> = emptyList()
    var failure: Throwable? = null

    override suspend fun getItems(forceRefresh: Boolean): List<Item> {
        failure?.let { throw it }
        return items
    }

    override suspend fun getItem(id: Long): Item = getItems().first { it.id == id }
}

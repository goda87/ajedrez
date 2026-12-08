package com.goda87.ajedrez.home.presentation.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.home.domain.GetItemUseCase
import com.goda87.ajedrez.home.domain.Item
import com.goda87.ajedrez.logging.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface HomeDetailUiState {
    data object Loading : HomeDetailUiState

    data object Error : HomeDetailUiState

    data class Content(val title: String, val body: String) : HomeDetailUiState
}

/**
 * A ViewModel with a route argument: [itemId] is *assisted* (supplied at creation by the screen), everything
 * else is injected. The screen obtains it with `assistedMetroViewModel<HomeDetailViewModel, Factory>`.
 */
@AssistedInject
internal class HomeDetailViewModel(
    @Assisted private val itemId: Long,
    private val getItem: GetItemUseCase,
    private val logger: Logger,
) : ViewModel() {
    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ManualViewModelAssistedFactory {
        fun create(
            @Assisted itemId: Long,
        ): HomeDetailViewModel
    }

    private val _state = MutableStateFlow<HomeDetailUiState>(HomeDetailUiState.Loading)
    val state: StateFlow<HomeDetailUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun retry() {
        _state.value = HomeDetailUiState.Loading
        load()
    }

    private fun load() {
        viewModelScope.launch {
            _state.value = try {
                getItem(itemId).toContent()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                logger.error(TAG, "Could not load item $itemId", error)
                HomeDetailUiState.Error
            }
        }
    }

    private fun Item.toContent() = HomeDetailUiState.Content(title = title, body = body)

    private companion object {
        const val TAG = "HomeDetailViewModel"
    }
}

package com.goda87.ajedrez.home.presentation.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.goda87.ajedrez.home.domain.GetItemsUseCase
import com.goda87.ajedrez.logging.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class HomeViewModel(
    private val getItems: GetItemsUseCase,
    private val logger: Logger,
) : ViewModel() {
    private val _state = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        load(forceRefresh = false)
    }

    fun retry() {
        _state.value = HomeUiState.Loading
        load(forceRefresh = true)
    }

    fun refresh() {
        _state.update { (it as? HomeUiState.Content)?.copy(isRefreshing = true) ?: HomeUiState.Loading }
        load(forceRefresh = true)
    }

    private fun load(forceRefresh: Boolean) {
        viewModelScope.launch {
            _state.value = try {
                val items = getItems(forceRefresh)
                if (items.isEmpty()) HomeUiState.Empty else HomeUiState.Content(items.map { it.toUi() })
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                logger.error(TAG, "Could not load items", error)
                HomeUiState.Error
            }
        }
    }

    private companion object {
        const val TAG = "HomeViewModel"
    }
}

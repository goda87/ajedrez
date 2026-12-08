package com.goda87.ajedrez.home.presentation.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.EmptyContent
import com.goda87.ajedrez.designsystem.component.ErrorContent
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.home.presentation.HomeRoute
import com.goda87.ajedrez.home.presentation.resources.Res
import com.goda87.ajedrez.home.presentation.resources.home_title
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource

/** Registers the screen. The only place that knows about the ViewModel; [HomeScreen] stays stateless. */
internal fun EntryProviderScope<NavKey>.homeScreen(onItemClick: (Long) -> Unit) {
    entry<HomeRoute> {
        val viewModel: HomeViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        HomeScreen(
            state = state,
            onItemClick = onItemClick,
            onRetry = viewModel::retry,
            onRefresh = viewModel::refresh,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    state: HomeUiState,
    onItemClick: (Long) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.home_title)) },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding)
        when (state) {
            HomeUiState.Loading -> LoadingContent(contentModifier)

            HomeUiState.Error -> ErrorContent(contentModifier, onRetry = onRetry)

            HomeUiState.Empty -> EmptyContent(contentModifier)

            is HomeUiState.Content -> PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = contentModifier,
            ) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.items, key = ItemUi::id) { item ->
                        ItemRow(item = item, onClick = { onItemClick(item.id) })
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemRow(item: ItemUi, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(item.summary, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    )
}

@Preview
@Composable
private fun HomeScreenPreview() {
    AppTheme {
        HomeScreen(
            state = HomeUiState.Content(
                items = List(5) { ItemUi(id = it.toLong(), title = "Item $it", summary = "Summary of item $it") },
            ),
            onItemClick = {},
            onRetry = {},
            onRefresh = {},
        )
    }
}

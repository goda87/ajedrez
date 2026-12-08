package com.goda87.ajedrez.home.presentation.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.ErrorContent
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.home.presentation.HomeDetailRoute
import com.goda87.ajedrez.home.presentation.resources.Res
import com.goda87.ajedrez.home.presentation.resources.home_detail_title
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.homeDetailScreen(onBack: () -> Unit) {
    entry<HomeDetailRoute> { route ->
        val viewModel = assistedMetroViewModel<HomeDetailViewModel, HomeDetailViewModel.Factory> {
            create(route.itemId)
        }
        val state by viewModel.state.collectAsStateWithLifecycle()
        HomeDetailScreen(state = state, onBack = onBack, onRetry = viewModel::retry)
    }
}

@Composable
internal fun HomeDetailScreen(
    state: HomeDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.home_detail_title), onBack = onBack) },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding)
        when (state) {
            HomeDetailUiState.Loading -> LoadingContent(contentModifier)

            HomeDetailUiState.Error -> ErrorContent(contentModifier, onRetry = onRetry)

            is HomeDetailUiState.Content -> Column(
                modifier = contentModifier.verticalScroll(rememberScrollState()).padding(AppTheme.spacing.m),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
            ) {
                Text(state.title, style = MaterialTheme.typography.headlineSmall)
                Text(state.body, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Preview
@Composable
private fun HomeDetailScreenPreview() {
    AppTheme {
        HomeDetailScreen(
            state = HomeDetailUiState.Content(title = "A title", body = "Some body text."),
            onBack = {},
            onRetry = {},
        )
    }
}

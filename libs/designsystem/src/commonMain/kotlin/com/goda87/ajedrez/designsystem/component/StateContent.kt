package com.goda87.ajedrez.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.goda87.ajedrez.designsystem.resources.Res
import com.goda87.ajedrez.designsystem.resources.common_empty
import com.goda87.ajedrez.designsystem.resources.common_error_generic
import com.goda87.ajedrez.designsystem.resources.common_retry
import com.goda87.ajedrez.designsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** Full-screen progress indicator for a `Loading` UI state. */
@Composable
public fun LoadingContent(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

/** Full-screen error with an optional retry, for an `Error` UI state. */
@Composable
public fun ErrorContent(
    modifier: Modifier = Modifier,
    message: String = stringResource(Res.string.common_error_generic),
    onRetry: (() -> Unit)? = null,
) {
    CenteredMessage(modifier = modifier, message = message) {
        if (onRetry != null) {
            Button(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
        }
    }
}

/** Full-screen placeholder for an `Empty` UI state. */
@Composable
public fun EmptyContent(
    modifier: Modifier = Modifier,
    message: String = stringResource(Res.string.common_empty),
) {
    CenteredMessage(modifier = modifier, message = message)
}

@Composable
private fun CenteredMessage(
    modifier: Modifier,
    message: String,
    action: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxSize().padding(AppTheme.spacing.l),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        action()
    }
}

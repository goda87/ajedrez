package com.goda87.ajedrez.settings.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.settings.domain.ThemeMode
import com.goda87.ajedrez.settings.presentation.resources.Res
import com.goda87.ajedrez.settings.presentation.resources.settings_about
import com.goda87.ajedrez.settings.presentation.resources.settings_change_pin
import com.goda87.ajedrez.settings.presentation.resources.settings_create_pin
import com.goda87.ajedrez.settings.presentation.resources.settings_offline_only
import com.goda87.ajedrez.settings.presentation.resources.settings_offline_only_hint
import com.goda87.ajedrez.settings.presentation.resources.settings_parental
import com.goda87.ajedrez.settings.presentation.resources.settings_theme
import com.goda87.ajedrez.settings.presentation.resources.settings_theme_dark
import com.goda87.ajedrez.settings.presentation.resources.settings_theme_light
import com.goda87.ajedrez.settings.presentation.resources.settings_theme_system
import com.goda87.ajedrez.settings.presentation.resources.settings_title
import com.goda87.ajedrez.settings.presentation.resources.settings_version
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.settingsScreen(navigator: Navigator) {
    entry<SettingsRoute> {
        val viewModel: SettingsViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        SettingsScreen(
            state = state,
            onThemeModeSelected = viewModel::onThemeModeSelected,
            onLinkClick = { navigator.navigate(it) },
            parental = ParentalActions(
                onOfflineOnlyChange = viewModel::onOfflineOnlyChange,
                onChangePin = viewModel::onChangePin,
            ),
        )
    }
}

@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    onThemeModeSelected: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    onLinkClick: (NavKey) -> Unit = {},
    parental: ParentalActions = ParentalActions(),
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.settings_title)) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            state.links.forEach { link ->
                ListItem(
                    modifier = Modifier.clickable { onLinkClick(link.route) }.testTag("settings_link_${link.order}"),
                    headlineContent = { Text(stringResource(link.label)) },
                    leadingContent = { Icon(link.icon, contentDescription = null) },
                )
            }

            SectionHeader(stringResource(Res.string.settings_parental))
            ListItem(
                modifier = Modifier
                    .toggleable(
                        value = state.offlineOnly,
                        onValueChange = parental.onOfflineOnlyChange,
                        role = Role.Switch,
                    ).testTag("settings_offline_only"),
                headlineContent = { Text(stringResource(Res.string.settings_offline_only)) },
                supportingContent = { Text(stringResource(Res.string.settings_offline_only_hint)) },
                trailingContent = { Switch(checked = state.offlineOnly, onCheckedChange = null) },
            )
            ListItem(
                modifier = Modifier.clickable(onClick = parental.onChangePin).testTag("settings_pin"),
                headlineContent = {
                    Text(
                        stringResource(
                            if (state.pinSet) Res.string.settings_change_pin else Res.string.settings_create_pin,
                        ),
                    )
                },
            )

            SectionHeader(stringResource(Res.string.settings_theme))
            Column(Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    ListItem(
                        modifier = Modifier.selectable(
                            selected = mode == state.themeMode,
                            onClick = { onThemeModeSelected(mode) },
                            role = Role.RadioButton,
                        ),
                        headlineContent = { Text(stringResource(mode.label)) },
                        leadingContent = { RadioButton(selected = mode == state.themeMode, onClick = null) },
                    )
                }
            }

            SectionHeader(stringResource(Res.string.settings_about))
            ListItem(
                headlineContent = { Text(state.appName) },
                supportingContent = {
                    Text(stringResource(Res.string.settings_version, state.versionName, state.versionCode.toString()))
                },
            )
        }
    }
}

/** The adult-only settings (ADR-0008); each asks for the PIN in the app-wide dialog before doing anything. */
internal data class ParentalActions(
    val onOfflineOnlyChange: (Boolean) -> Unit = {},
    val onChangePin: () -> Unit = {},
)

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.s),
    )
}

private val ThemeMode.label: StringResource
    get() = when (this) {
        ThemeMode.SYSTEM -> Res.string.settings_theme_system
        ThemeMode.LIGHT -> Res.string.settings_theme_light
        ThemeMode.DARK -> Res.string.settings_theme_dark
    }

@Preview
@Composable
private fun SettingsScreenPreview() {
    AppTheme {
        SettingsScreen(
            state = SettingsUiState(ThemeMode.SYSTEM, appName = "Template App", versionName = "1.0.0", versionCode = 1),
            onThemeModeSelected = {},
        )
    }
}

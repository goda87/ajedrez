package com.goda87.ajedrez.play.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.CoachWarnings
import com.goda87.ajedrez.play.domain.ObserveCoachSettingsUseCase
import com.goda87.ajedrez.play.domain.UpdateCoachSettingsUseCase
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.coach_settings_enabled
import com.goda87.ajedrez.play.presentation.resources.coach_settings_intro
import com.goda87.ajedrez.play.presentation.resources.coach_settings_threats
import com.goda87.ajedrez.play.presentation.resources.coach_settings_threats_detail
import com.goda87.ajedrez.play.presentation.resources.coach_settings_title
import com.goda87.ajedrez.play.presentation.resources.coach_settings_warnings
import com.goda87.ajedrez.play.presentation.resources.coach_settings_warnings_always
import com.goda87.ajedrez.play.presentation.resources.coach_settings_warnings_blunders
import com.goda87.ajedrez.play.presentation.resources.coach_settings_warnings_never
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

/** Ajustes › Entrenador: the active player's coach settings. */
@Serializable
public data object CoachSettingsRoute : NavKey

internal fun EntryProviderScope<NavKey>.coachSettingsScreen(navigator: Navigator) {
    entry<CoachSettingsRoute> {
        val viewModel: CoachSettingsViewModel = metroViewModel()
        val settings by viewModel.settings.collectAsStateWithLifecycle()
        CoachSettingsScreen(settings, onChange = viewModel::onChange, onBack = navigator::goBack)
    }
}

/** No loading or error state: the settings are in memory, with defaults, from the start. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
internal class CoachSettingsViewModel(
    observeCoachSettings: ObserveCoachSettingsUseCase,
    private val updateCoachSettings: UpdateCoachSettingsUseCase,
    private val logger: Logger,
) : ViewModel() {
    val settings: StateFlow<CoachSettings> = observeCoachSettings()

    fun onChange(change: (CoachSettings) -> CoachSettings) {
        viewModelScope.launch {
            try {
                updateCoachSettings(change)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                // The controls follow the stored settings, so they simply stay as they were.
                logger.error(TAG, "Could not save the coach settings", error)
            }
        }
    }

    private companion object {
        const val TAG = "CoachSettingsViewModel"
    }
}

@Composable
internal fun CoachSettingsScreen(
    settings: CoachSettings,
    onChange: ((CoachSettings) -> CoachSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.coach_settings_title), onBack = onBack) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(AppTheme.spacing.m),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        ) {
            Text(stringResource(Res.string.coach_settings_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
            SwitchRow(
                label = stringResource(Res.string.coach_settings_enabled),
                checked = settings.enabled,
                tag = "coach_enabled",
            ) { enabled -> onChange { it.copy(enabled = enabled) } }
            if (settings.enabled) {
                WarningsPicker(settings.warnings) { warnings -> onChange { it.copy(warnings = warnings) } }
                SwitchRow(
                    label = stringResource(Res.string.coach_settings_threats),
                    detail = stringResource(Res.string.coach_settings_threats_detail),
                    checked = settings.showThreats,
                    tag = "coach_threats",
                ) { show -> onChange { it.copy(showThreats = show) } }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    tag: String,
    detail: String? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
    }
}

@Composable
private fun WarningsPicker(selected: CoachWarnings, onChange: (CoachWarnings) -> Unit) {
    val options = listOf(
        CoachWarnings.ALWAYS to Res.string.coach_settings_warnings_always,
        CoachWarnings.BLUNDERS to Res.string.coach_settings_warnings_blunders,
        CoachWarnings.NEVER to Res.string.coach_settings_warnings_never,
    )
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        Text(stringResource(Res.string.coach_settings_warnings), style = MaterialTheme.typography.bodyLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (warnings, label) ->
                SegmentedButton(
                    selected = warnings == selected,
                    onClick = { onChange(warnings) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    modifier = Modifier.testTag("coach_warnings_${warnings.name.lowercase()}"),
                ) { Text(stringResource(label)) }
            }
        }
    }
}

@Preview
@Composable
private fun CoachSettingsScreenPreview() {
    AppTheme { CoachSettingsScreen(CoachSettings.forChild, onChange = {}, onBack = {}) }
}

package com.goda87.ajedrez.play.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.play.domain.BotProgress
import com.goda87.ajedrez.play.domain.BotRecord
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.coach_settings_enabled
import com.goda87.ajedrez.play.presentation.resources.play_bot_beaten
import com.goda87.ajedrez.play.presentation.resources.play_bot_elo
import com.goda87.ajedrez.play.presentation.resources.play_bot_next
import com.goda87.ajedrez.play.presentation.resources.play_new_game_black
import com.goda87.ajedrez.play.presentation.resources.play_new_game_guest
import com.goda87.ajedrez.play.presentation.resources.play_new_game_side
import com.goda87.ajedrez.play.presentation.resources.play_new_game_start
import com.goda87.ajedrez.play.presentation.resources.play_new_game_title
import com.goda87.ajedrez.play.presentation.resources.play_new_game_vs_bot
import com.goda87.ajedrez.play.presentation.resources.play_new_game_vs_human
import com.goda87.ajedrez.play.presentation.resources.play_new_game_vs_human_hint
import com.goda87.ajedrez.play.presentation.resources.play_new_game_white
import com.goda87.ajedrez.play.presentation.resources.play_side_black
import com.goda87.ajedrez.play.presentation.resources.play_side_random
import com.goda87.ajedrez.play.presentation.resources.play_side_white
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** "Nueva partida", pushed on the play tab's stack. */
@Serializable
public data object NewGameRoute : NavKey

internal fun EntryProviderScope<NavKey>.newGameScreen(navigator: Navigator) {
    entry<NewGameRoute> {
        val viewModel: NewGameViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        LaunchedEffect(viewModel) {
            viewModel.events.collect { event ->
                when (event) {
                    NewGameEvent.Started -> navigator.goBack()
                }
            }
        }
        NewGameScreen(
            state = state,
            actions = NewGameActions(
                onBack = navigator::goBack,
                onSideChange = viewModel::onSideChange,
                onPlayerChange = viewModel::onPlayerChange,
                onPassAndPlay = viewModel::onPassAndPlay,
                onBotChosen = viewModel::onBotChosen,
                onCoachChange = viewModel::onCoachChange,
            ),
        )
    }
}

internal data class NewGameActions(
    val onBack: () -> Unit = {},
    val onSideChange: (Side?) -> Unit = {},
    /** `null` name = a guest. */
    val onPlayerChange: (Side, String?) -> Unit = { _, _ -> },
    val onPassAndPlay: () -> Unit = {},
    /** The bot's id and its name as shown. */
    val onBotChosen: (String, String) -> Unit = { _, _ -> },
    val onCoachChange: (Boolean) -> Unit = {},
)

/** One tap starts the game: big targets, few words, for children. */
@Composable
internal fun NewGameScreen(state: NewGameUiState, actions: NewGameActions, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(title = stringResource(Res.string.play_new_game_title), onBack = actions.onBack)
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(AppTheme.spacing.m),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        ) {
            item {
                ElevatedCard(
                    onClick = actions.onPassAndPlay,
                    modifier = Modifier.fillMaxWidth().testTag("pass_and_play"),
                ) {
                    Column(Modifier.padding(AppTheme.spacing.m)) {
                        Text(
                            stringResource(Res.string.play_new_game_vs_human),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            stringResource(Res.string.play_new_game_vs_human_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.playerNames.isNotEmpty()) {
                            PlayerPicker(Side.WHITE, state, actions.onPlayerChange)
                            PlayerPicker(Side.BLACK, state, actions.onPlayerChange)
                            // With pickers inside, the card no longer reads as a button by itself.
                            Button(
                                onClick = actions.onPassAndPlay,
                                modifier = Modifier.fillMaxWidth().padding(top = AppTheme.spacing.m)
                                    .testTag("start_pass_and_play"),
                            ) {
                                Text(stringResource(Res.string.play_new_game_start))
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    stringResource(Res.string.play_new_game_vs_bot),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = AppTheme.spacing.m),
                )
            }
            item { SidePicker(state.humanSide, actions.onSideChange) }
            item { CoachSwitch(state.coachEnabled, actions.onCoachChange) }
            items(state.bots, key = { it.id }) { bot ->
                val name = stringResource(bot.name)
                BotCard(
                    bot = bot,
                    highlighted = bot.id == state.lastBotId,
                    wins = state.progress.records[bot.id]?.wins ?: 0,
                    isNext = bot.id == state.progress.nextBotId,
                    onClick = { actions.onBotChosen(bot.id, name) },
                )
            }
        }
    }
}

/** Who plays [side] in a two-player game: one of the profiles or a guest. */
@Composable
private fun PlayerPicker(side: Side, state: NewGameUiState, onChange: (Side, String?) -> Unit) {
    val selected = state.players.of(side)
    val label = if (side == Side.WHITE) Res.string.play_new_game_white else Res.string.play_new_game_black
    Column(Modifier.padding(top = AppTheme.spacing.s)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
            (state.playerNames + null).forEach { name ->
                FilterChip(
                    selected = selected == name,
                    onClick = { onChange(side, name) },
                    label = { Text(name ?: stringResource(Res.string.play_new_game_guest)) },
                    modifier = Modifier.testTag("${side.name.lowercase()}_${name ?: "guest"}"),
                )
            }
        }
    }
}

/** The coach helps in games against the bots; the rest of its settings live in Ajustes › Entrenador. */
@Composable
private fun CoachSwitch(enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.coach_settings_enabled), modifier = Modifier.weight(1f))
        Switch(checked = enabled, onCheckedChange = onChange, modifier = Modifier.testTag("coach_switch"))
    }
}

@Composable
private fun SidePicker(selected: Side?, onChange: (Side?) -> Unit) {
    val options = listOf(
        Side.WHITE to Res.string.play_side_white,
        null to Res.string.play_side_random,
        Side.BLACK to Res.string.play_side_black,
    )
    Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
        Text(stringResource(Res.string.play_new_game_side), color = MaterialTheme.colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (side, label) ->
                SegmentedButton(
                    selected = selected == side,
                    onClick = { onChange(side) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    modifier = Modifier.testTag("side_${side?.name ?: "RANDOM"}"),
                ) {
                    Text(stringResource(label))
                }
            }
        }
    }
}

@Composable
private fun BotCard(bot: BotUi, highlighted: Boolean, wins: Int, isNext: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("bot_${bot.id}"),
        colors = if (highlighted) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(
            modifier = Modifier.padding(AppTheme.spacing.m),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BotAvatar(bot)
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
                    Text(
                        stringResource(bot.name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(Res.string.play_bot_elo, bot.approxElo),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(stringResource(bot.phrases.line), style = MaterialTheme.typography.bodyMedium)
                BotProgressLine(bot.id, wins, isNext)
            }
        }
    }
}

/** Beaten bots get a star; the weakest one not beaten yet is the next challenge. */
@Composable
private fun BotProgressLine(botId: String, wins: Int, isNext: Boolean) {
    when {
        wins > 0 -> Row(
            modifier = Modifier.padding(top = AppTheme.spacing.xs).testTag("bot_beaten_$botId"),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Decorative: the text says the same.
            Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
            Text(
                pluralStringResource(Res.plurals.play_bot_beaten, wins, wins),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }

        isNext -> Text(
            stringResource(Res.string.play_bot_next),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = AppTheme.spacing.xs).testTag("bot_next_$botId"),
        )
    }
}

@Preview
@Composable
private fun NewGameScreenPreview() {
    AppTheme {
        NewGameScreen(
            NewGameUiState(
                bots = listOf("ant" to 150, "owl" to 650, "robot" to 3000).map { (id, elo) -> botUi(id, elo) },
                humanSide = Side.WHITE,
                lastBotId = "owl",
                playerNames = listOf("Ana", "Leo"),
                players = Players(white = "Ana", black = "Leo"),
                progress = BotProgress(mapOf("ant" to BotRecord(wins = 2)), nextBotId = "owl"),
            ),
            NewGameActions(),
        )
    }
}

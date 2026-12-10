package com.goda87.ajedrez.play.presentation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.chessboard.ChessBoard
import com.goda87.ajedrez.chessboard.localizedSan
import com.goda87.ajedrez.coach.Motifs
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.MoveContext
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.GameReviewLinks
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.TopBarAction
import com.goda87.ajedrez.play.domain.BotInfo
import com.goda87.ajedrez.play.domain.CoachSettings
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.play_bot_draw
import com.goda87.ajedrez.play.presentation.resources.play_bot_in_check
import com.goda87.ajedrez.play.presentation.resources.play_bot_thinking
import com.goda87.ajedrez.play.presentation.resources.play_confirm_draw
import com.goda87.ajedrez.play.presentation.resources.play_confirm_no
import com.goda87.ajedrez.play.presentation.resources.play_confirm_resign
import com.goda87.ajedrez.play.presentation.resources.play_confirm_yes
import com.goda87.ajedrez.play.presentation.resources.play_my_games
import com.goda87.ajedrez.play.presentation.resources.play_new_game
import com.goda87.ajedrez.play.presentation.resources.play_no_moves_yet
import com.goda87.ajedrez.play.presentation.resources.play_offer_draw
import com.goda87.ajedrez.play.presentation.resources.play_rematch
import com.goda87.ajedrez.play.presentation.resources.play_resign
import com.goda87.ajedrez.play.presentation.resources.play_review_game
import com.goda87.ajedrez.play.presentation.resources.play_rotate_board
import com.goda87.ajedrez.play.presentation.resources.play_title
import com.goda87.ajedrez.play.presentation.resources.play_turn_named
import com.goda87.ajedrez.play.presentation.resources.play_undo
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.playScreen(
    navigator: Navigator,
    topBarActions: List<TopBarAction>,
    reviewLinks: GameReviewLinks,
) {
    entry<PlayRoute> {
        val viewModel: PlayViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        PlayScreen(
            state = state,
            actions = PlayActions(
                onMove = viewModel::onMove,
                onUndo = viewModel::onUndo,
                onResign = viewModel::onResign,
                onAgreeDraw = viewModel::onAgreeDraw,
                onNewGame = { navigator.navigate(NewGameRoute) },
                onRematch = viewModel::onRematch,
                onRotateBoardChange = viewModel::onRotateBoardChange,
                onReview = { key -> navigator.navigate(reviewLinks.review(key)) },
                onMyGames = { navigator.navigate(reviewLinks.games) },
                coach = CoachActions(
                    onHint = viewModel::onHint,
                    onUndo = viewModel::onUndo,
                    onKeep = viewModel::onKeepMove,
                ),
            ),
            topBarActions = { topBarActions.forEach { it.Content() } },
        )
    }
}

internal data class PlayActions(
    val onMove: (Move) -> Unit = {},
    val onUndo: () -> Unit = {},
    val onResign: () -> Unit = {},
    val onAgreeDraw: () -> Unit = {},
    val onNewGame: () -> Unit = {},
    val onRematch: () -> Unit = {},
    val onRotateBoardChange: (Boolean) -> Unit = {},
    val onReview: (String) -> Unit = {},
    val onMyGames: () -> Unit = {},
    val coach: CoachActions = CoachActions(),
)

/** Actions that ask for confirmation first. */
private enum class Confirmation(val question: StringResource) {
    RESIGN(Res.string.play_confirm_resign),
    DRAW(Res.string.play_confirm_draw),
}

@Composable
internal fun PlayScreen(
    state: PlayUiState,
    actions: PlayActions,
    modifier: Modifier = Modifier,
    topBarActions: @Composable RowScope.() -> Unit = {},
) {
    var pending by rememberSaveable { mutableStateOf<Confirmation?>(null) }
    val confirm: (Confirmation) -> Unit = { pending = it }

    Scaffold(
        modifier = modifier,
        topBar = {
            AppTopBar(title = stringResource(Res.string.play_title)) {
                IconButton(onClick = actions.onMyGames, modifier = Modifier.testTag("my_games")) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(Res.string.play_my_games))
                }
                topBarActions()
            }
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).padding(AppTheme.spacing.m)) {
            val spacing = Arrangement.spacedBy(AppTheme.spacing.m)
            if (maxWidth > maxHeight) {
                Row(horizontalArrangement = spacing) {
                    ChessBoard(state.board, onMove = actions.onMove, modifier = Modifier.fillMaxHeight())
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = spacing) {
                        GamePanel(state, actions, confirm, wide = true)
                    }
                }
            } else {
                // Scrolls: the board is always a full-width square, and the coach, the moves and the buttons go
                // below it. Squeezing them into the screen height made them overlap the board.
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = spacing) {
                    state.bot?.let { BotHeader(it) }
                    StatusText(state.status)
                    ChessBoard(state.board, onMove = actions.onMove, modifier = Modifier.fillMaxWidth())
                    GamePanel(state, actions, confirm, wide = false)
                }
            }
        }
    }

    pending?.let { confirmation ->
        ConfirmDialog(
            question = stringResource(confirmation.question),
            onConfirm = {
                pending = null
                when (confirmation) {
                    Confirmation.RESIGN -> actions.onResign()
                    Confirmation.DRAW -> actions.onAgreeDraw()
                }
            },
            onDismiss = { pending = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.GamePanel(
    state: PlayUiState,
    actions: PlayActions,
    confirm: (Confirmation) -> Unit,
    wide: Boolean,
) {
    if (wide) {
        state.bot?.let { BotHeader(it) }
        StatusText(state.status)
    }
    state.coach?.let { CoachPanel(it, actions.coach) }
    MoveList(state.moves, wide)
    val isOver = state.status is GameStatusUi.Finished
    // Wraps on narrow phones (a Pixel 4 cut "Rendirse" in two).
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        OutlinedButton(onClick = actions.onUndo, enabled = state.canUndo, modifier = Modifier.testTag("undo")) {
            Text(stringResource(Res.string.play_undo))
        }
        // A bot cannot agree to a draw (yet): the person can resign or play on.
        if (!state.isAgainstBot) {
            OutlinedButton(onClick = { confirm(Confirmation.DRAW) }, enabled = !isOver && state.canEnd) {
                Text(stringResource(Res.string.play_offer_draw))
            }
        }
        OutlinedButton(onClick = { confirm(Confirmation.RESIGN) }, enabled = !isOver && state.canEnd) {
            Text(stringResource(Res.string.play_resign))
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        if (isOver) {
            Button(onClick = actions.onRematch, modifier = Modifier.testTag("rematch")) {
                Text(stringResource(Res.string.play_rematch))
            }
        }
        state.reviewKey?.let { key ->
            OutlinedButton(onClick = { actions.onReview(key) }, modifier = Modifier.testTag("review_game")) {
                Text(stringResource(Res.string.play_review_game))
            }
        }
        // Starting another game never loses this one: it goes to the archive.
        TextButton(onClick = actions.onNewGame, modifier = Modifier.testTag("new_game")) {
            Text(stringResource(Res.string.play_new_game))
        }
    }
    if (!state.isAgainstBot) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.play_rotate_board), modifier = Modifier.weight(1f))
            Switch(checked = state.rotateBoard, onCheckedChange = actions.onRotateBoardChange)
        }
    }
}

@Composable
private fun BotHeader(opponent: BotOpponentUi) {
    val name = stringResource(opponent.bot.name)
    val phrases = opponent.bot.phrases
    val says = when (opponent.mood) {
        BotMood.GREETING, BotMood.WAITING -> stringResource(phrases.line)
        BotMood.THINKING -> stringResource(Res.string.play_bot_thinking, name)
        BotMood.IN_CHECK -> stringResource(Res.string.play_bot_in_check)
        BotMood.GAVE_CHECK -> stringResource(phrases.check)
        BotMood.WON -> stringResource(phrases.won)
        BotMood.LOST -> stringResource(phrases.lost)
        BotMood.DRAW -> stringResource(Res.string.play_bot_draw)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag("bot_header"),
    ) {
        BotAvatar(opponent.bot)
        Column {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(says, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("bot_says"))
        }
    }
}

@Composable
private fun StatusText(status: GameStatusUi) {
    // "¡Jaque!" wins over the name: it is what the player must notice.
    val name = (status as? GameStatusUi.Turn)?.takeUnless { it.inCheck }?.playerName
    Text(
        text = if (name != null) stringResource(Res.string.play_turn_named, name) else stringResource(status.label),
        style = MaterialTheme.typography.titleLarge,
        color = when (status) {
            is GameStatusUi.Finished -> MaterialTheme.colorScheme.primary
            is GameStatusUi.Turn -> MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier.testTag("status"),
    )
}

@Composable
private fun MoveList(moves: List<MoveUi>, wide: Boolean) {
    if (moves.isEmpty()) {
        Text(stringResource(Res.string.play_no_moves_yet), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val scroll = rememberScrollState()
    LaunchedEffect(moves.size) { scroll.animateScrollTo(scroll.maxValue) }
    if (wide) {
        // One line per move number: "1. e4 e5".
        val lines = moves.fold(mutableListOf<MutableList<MoveUi>>()) { acc, move ->
            if (move.number != null || acc.isEmpty()) acc += mutableListOf(move) else acc.last() += move
            acc
        }
        Column { lines.forEach { MoveLine(it) } }
    } else {
        Row(Modifier.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
            moves.forEach { MoveLine(listOf(it)) }
        }
    }
}

@Composable
private fun MoveLine(moves: List<MoveUi>) {
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
        moves.forEach { move ->
            move.number?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(localizedSan(move.san), fontWeight = if (move.isLast) FontWeight.Bold else FontWeight.Normal)
        }
    }
}

@Composable
private fun ConfirmDialog(question: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(question) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(Res.string.play_confirm_yes)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.play_confirm_no)) } },
    )
}

@Preview
@Composable
private fun PlayScreenPreview() {
    val game = listOf("e4", "e5", "Nf3", "Nc6", "Bb5").fold(Game.new()) { g, m -> g.playSan(m) }
    AppTheme { PlayScreen(LocalGame(game).toUiState(), PlayActions()) }
}

@Preview
@Composable
private fun PlayScreenAgainstBotPreview() {
    val game = listOf("e4", "e5", "Nf3").fold(Game.new()) { g, m -> g.playSan(m) }
    val local = LocalGame(game, opponent = Opponent.Bot("owl", Side.BLACK))
    AppTheme { PlayScreen(local.toUiState(listOf(BotInfo("owl", 650))), PlayActions()) }
}

@Preview
@Composable
private fun PlayScreenCoachWarningPreview() {
    // 1. e4 e5 2. Qh5 Nc6 3. Qxe5+??: the coach stops the game before the bot takes the queen.
    val game = listOf("e4", "e5", "Qh5", "Nc6", "Qxe5+").fold(Game.new()) { g, m -> g.playSan(m) }
    val local = LocalGame(game, opponent = Opponent.Bot("owl", Side.BLACK))
    val hanging = Motifs.detect(MoveContext(game.positions[4], game.moves[4])).first { !it.isGood }
    val coach = CoachState(message = CoachMessage.Warning(MoveClass.BLUNDER, hanging), messageGame = game)
    AppTheme {
        PlayScreen(
            local.toUiState(
                listOf(BotInfo("owl", 650)),
            ).withCoach(local, mapOf(Side.WHITE to CoachSettings.forChild), coach),
            PlayActions(),
        )
    }
}

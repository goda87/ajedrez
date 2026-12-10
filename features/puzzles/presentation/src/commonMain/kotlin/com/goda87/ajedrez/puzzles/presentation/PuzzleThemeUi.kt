package com.goda87.ajedrez.puzzles.presentation

import androidx.compose.runtime.Composable
import com.goda87.ajedrez.puzzles.domain.PuzzleTheme
import com.goda87.ajedrez.puzzles.presentation.resources.Res
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_backRankMate
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_capturingDefender
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_discoveredAttack
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_doubleCheck
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_fork
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_hangingPiece
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_mateIn1
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_mateIn2
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_pin
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_promotion
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_skewer
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_smotheredMate
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_theme_trappedPiece
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PuzzleTheme.label(): String = stringResource(labelResource)

private val PuzzleTheme.labelResource: StringResource
    get() = when (this) {
        PuzzleTheme.MATE_IN_1 -> Res.string.puzzles_theme_mateIn1
        PuzzleTheme.MATE_IN_2 -> Res.string.puzzles_theme_mateIn2
        PuzzleTheme.HANGING_PIECE -> Res.string.puzzles_theme_hangingPiece
        PuzzleTheme.FORK -> Res.string.puzzles_theme_fork
        PuzzleTheme.PIN -> Res.string.puzzles_theme_pin
        PuzzleTheme.SKEWER -> Res.string.puzzles_theme_skewer
        PuzzleTheme.DISCOVERED_ATTACK -> Res.string.puzzles_theme_discoveredAttack
        PuzzleTheme.BACK_RANK_MATE -> Res.string.puzzles_theme_backRankMate
        PuzzleTheme.PROMOTION -> Res.string.puzzles_theme_promotion
        PuzzleTheme.TRAPPED_PIECE -> Res.string.puzzles_theme_trappedPiece
        PuzzleTheme.CAPTURING_DEFENDER -> Res.string.puzzles_theme_capturingDefender
        PuzzleTheme.DOUBLE_CHECK -> Res.string.puzzles_theme_doubleCheck
        PuzzleTheme.SMOTHERED_MATE -> Res.string.puzzles_theme_smotheredMate
    }

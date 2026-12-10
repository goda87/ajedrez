package com.goda87.ajedrez.coachui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coachui.resources.Res
import com.goda87.ajedrez.coachui.resources.coach_class_best
import com.goda87.ajedrez.coachui.resources.coach_class_blunder
import com.goda87.ajedrez.coachui.resources.coach_class_brilliant
import com.goda87.ajedrez.coachui.resources.coach_class_excellent
import com.goda87.ajedrez.coachui.resources.coach_class_good
import com.goda87.ajedrez.coachui.resources.coach_class_inaccuracy
import com.goda87.ajedrez.coachui.resources.coach_class_missed_win
import com.goda87.ajedrez.coachui.resources.coach_class_mistake
import com.goda87.ajedrez.coachui.resources.coach_name
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The coach's name, "Profe Peón". */
@Composable
public fun coachName(): String = stringResource(Res.string.coach_name)

/** Placeholder art, like the bots': a teal circle with an initial, until the owner picks a picture. */
@Composable
public fun CoachAvatar(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(
        modifier.size(size).background(Color(CoachColors.AVATAR), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(coachName().take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
}

/** "Error grave", "La mejor"… */
@Composable
public fun MoveClass.label(): String = stringResource(labelResource)

private val MoveClass.labelResource: StringResource
    get() = when (this) {
        MoveClass.BRILLIANT -> Res.string.coach_class_brilliant
        MoveClass.BEST -> Res.string.coach_class_best
        MoveClass.EXCELLENT -> Res.string.coach_class_excellent
        MoveClass.GOOD -> Res.string.coach_class_good
        MoveClass.INACCURACY -> Res.string.coach_class_inaccuracy
        MoveClass.MISTAKE -> Res.string.coach_class_mistake
        MoveClass.BLUNDER -> Res.string.coach_class_blunder
        MoveClass.MISSED_WIN -> Res.string.coach_class_missed_win
    }

/** The colour of a classification, from green (good) through yellow to red, as chess sites use. */
public val MoveClass.color: Color
    get() = Color(
        when (this) {
            MoveClass.BRILLIANT -> CoachColors.BRILLIANT
            MoveClass.BEST -> CoachColors.BEST
            MoveClass.EXCELLENT -> CoachColors.EXCELLENT
            MoveClass.GOOD -> CoachColors.GOOD
            MoveClass.INACCURACY -> CoachColors.INACCURACY
            MoveClass.MISTAKE -> CoachColors.MISTAKE
            MoveClass.BLUNDER -> CoachColors.BLUNDER
            MoveClass.MISSED_WIN -> CoachColors.MISSED_WIN
        },
    )

/** A round badge with the classification's colour and sign (`!!`, a star, `?`…), described by its label. */
@Composable
public fun MoveClassBadge(classification: MoveClass, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val description = classification.label()
    Box(
        modifier
            .size(size)
            .background(classification.color, CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        val icon = classification.icon
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * BadgeStyle.ICON_SCALE),
            )
        } else {
            Text(
                classification.sign,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * BadgeStyle.TEXT_SCALE).sp,
            )
        }
    }
}

private object BadgeStyle {
    const val ICON_SCALE = 0.7f
    const val TEXT_SCALE = 0.5f
}

private val MoveClass.icon: ImageVector?
    get() = when (this) {
        MoveClass.BEST -> Icons.Filled.Star
        MoveClass.EXCELLENT -> Icons.Filled.ThumbUp
        MoveClass.GOOD -> Icons.Filled.Check
        MoveClass.MISSED_WIN -> Icons.Filled.Close
        else -> null
    }

private val MoveClass.sign: String
    get() = when (this) {
        MoveClass.BRILLIANT -> "!!"
        MoveClass.INACCURACY -> "?!"
        MoveClass.MISTAKE -> "?"
        MoveClass.BLUNDER -> "??"
        else -> ""
    }

private object CoachColors {
    const val AVATAR = 0xFF26A69A
    const val BRILLIANT = 0xFF1BACA6
    const val BEST = 0xFF5C9A2E
    const val EXCELLENT = 0xFF7DAF3C
    const val GOOD = 0xFF8AA67E
    const val INACCURACY = 0xFFE0A800
    const val MISTAKE = 0xFFF07B1F
    const val BLUNDER = 0xFFD93025
    const val MISSED_WIN = 0xFFB05AC8
}

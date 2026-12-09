package com.goda87.ajedrez.play.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goda87.ajedrez.play.presentation.resources.Res
import com.goda87.ajedrez.play.presentation.resources.bot_ant_check
import com.goda87.ajedrez.play.presentation.resources.bot_ant_line
import com.goda87.ajedrez.play.presentation.resources.bot_ant_lost
import com.goda87.ajedrez.play.presentation.resources.bot_ant_name
import com.goda87.ajedrez.play.presentation.resources.bot_ant_won
import com.goda87.ajedrez.play.presentation.resources.bot_bear_check
import com.goda87.ajedrez.play.presentation.resources.bot_bear_line
import com.goda87.ajedrez.play.presentation.resources.bot_bear_lost
import com.goda87.ajedrez.play.presentation.resources.bot_bear_name
import com.goda87.ajedrez.play.presentation.resources.bot_bear_won
import com.goda87.ajedrez.play.presentation.resources.bot_cat_check
import com.goda87.ajedrez.play.presentation.resources.bot_cat_line
import com.goda87.ajedrez.play.presentation.resources.bot_cat_lost
import com.goda87.ajedrez.play.presentation.resources.bot_cat_name
import com.goda87.ajedrez.play.presentation.resources.bot_cat_won
import com.goda87.ajedrez.play.presentation.resources.bot_dragon_check
import com.goda87.ajedrez.play.presentation.resources.bot_dragon_line
import com.goda87.ajedrez.play.presentation.resources.bot_dragon_lost
import com.goda87.ajedrez.play.presentation.resources.bot_dragon_name
import com.goda87.ajedrez.play.presentation.resources.bot_dragon_won
import com.goda87.ajedrez.play.presentation.resources.bot_eagle_check
import com.goda87.ajedrez.play.presentation.resources.bot_eagle_line
import com.goda87.ajedrez.play.presentation.resources.bot_eagle_lost
import com.goda87.ajedrez.play.presentation.resources.bot_eagle_name
import com.goda87.ajedrez.play.presentation.resources.bot_eagle_won
import com.goda87.ajedrez.play.presentation.resources.bot_fox_check
import com.goda87.ajedrez.play.presentation.resources.bot_fox_line
import com.goda87.ajedrez.play.presentation.resources.bot_fox_lost
import com.goda87.ajedrez.play.presentation.resources.bot_fox_name
import com.goda87.ajedrez.play.presentation.resources.bot_fox_won
import com.goda87.ajedrez.play.presentation.resources.bot_lion_check
import com.goda87.ajedrez.play.presentation.resources.bot_lion_line
import com.goda87.ajedrez.play.presentation.resources.bot_lion_lost
import com.goda87.ajedrez.play.presentation.resources.bot_lion_name
import com.goda87.ajedrez.play.presentation.resources.bot_lion_won
import com.goda87.ajedrez.play.presentation.resources.bot_owl_check
import com.goda87.ajedrez.play.presentation.resources.bot_owl_line
import com.goda87.ajedrez.play.presentation.resources.bot_owl_lost
import com.goda87.ajedrez.play.presentation.resources.bot_owl_name
import com.goda87.ajedrez.play.presentation.resources.bot_owl_won
import com.goda87.ajedrez.play.presentation.resources.bot_rabbit_check
import com.goda87.ajedrez.play.presentation.resources.bot_rabbit_line
import com.goda87.ajedrez.play.presentation.resources.bot_rabbit_lost
import com.goda87.ajedrez.play.presentation.resources.bot_rabbit_name
import com.goda87.ajedrez.play.presentation.resources.bot_rabbit_won
import com.goda87.ajedrez.play.presentation.resources.bot_robot_check
import com.goda87.ajedrez.play.presentation.resources.bot_robot_line
import com.goda87.ajedrez.play.presentation.resources.bot_robot_lost
import com.goda87.ajedrez.play.presentation.resources.bot_robot_name
import com.goda87.ajedrez.play.presentation.resources.bot_robot_won
import com.goda87.ajedrez.play.presentation.resources.bot_wolf_check
import com.goda87.ajedrez.play.presentation.resources.bot_wolf_line
import com.goda87.ajedrez.play.presentation.resources.bot_wolf_lost
import com.goda87.ajedrez.play.presentation.resources.bot_wolf_name
import com.goda87.ajedrez.play.presentation.resources.bot_wolf_won
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * How a bot looks. Placeholder art (a coloured circle with an initial) until the owner picks the characters'
 * final names and pictures (`docs/ROADMAP.md`, pending decisions).
 */
internal data class BotUi(
    val id: String,
    val approxElo: Int,
    val name: StringResource,
    val phrases: BotPhrases,
    val color: Color,
)

/** What each character says: its own voice at the key moments ([BotMood]). */
internal data class BotPhrases(
    /** Its motto: in the gallery and while waiting for the person's move. */
    val line: StringResource,
    /** It has just given check. */
    val check: StringResource,
    val won: StringResource,
    val lost: StringResource,
)

private data class BotLook(val name: StringResource, val phrases: BotPhrases, val color: Long)

private val looks = mapOf(
    "ant" to BotLook(
        Res.string.bot_ant_name,
        BotPhrases(Res.string.bot_ant_line, Res.string.bot_ant_check, Res.string.bot_ant_won, Res.string.bot_ant_lost),
        0xFFE57373,
    ),
    "rabbit" to BotLook(
        Res.string.bot_rabbit_name,
        BotPhrases(
            Res.string.bot_rabbit_line,
            Res.string.bot_rabbit_check,
            Res.string.bot_rabbit_won,
            Res.string.bot_rabbit_lost,
        ),
        0xFFF06292,
    ),
    "cat" to BotLook(
        Res.string.bot_cat_name,
        BotPhrases(Res.string.bot_cat_line, Res.string.bot_cat_check, Res.string.bot_cat_won, Res.string.bot_cat_lost),
        0xFFFFB74D,
    ),
    "owl" to BotLook(
        Res.string.bot_owl_name,
        BotPhrases(Res.string.bot_owl_line, Res.string.bot_owl_check, Res.string.bot_owl_won, Res.string.bot_owl_lost),
        0xFFA1887F,
    ),
    "fox" to BotLook(
        Res.string.bot_fox_name,
        BotPhrases(Res.string.bot_fox_line, Res.string.bot_fox_check, Res.string.bot_fox_won, Res.string.bot_fox_lost),
        0xFFFF8A65,
    ),
    "wolf" to BotLook(
        Res.string.bot_wolf_name,
        BotPhrases(
            Res.string.bot_wolf_line,
            Res.string.bot_wolf_check,
            Res.string.bot_wolf_won,
            Res.string.bot_wolf_lost,
        ),
        0xFF90A4AE,
    ),
    "bear" to BotLook(
        Res.string.bot_bear_name,
        BotPhrases(
            Res.string.bot_bear_line,
            Res.string.bot_bear_check,
            Res.string.bot_bear_won,
            Res.string.bot_bear_lost,
        ),
        0xFF8D6E63,
    ),
    "eagle" to BotLook(
        Res.string.bot_eagle_name,
        BotPhrases(
            Res.string.bot_eagle_line,
            Res.string.bot_eagle_check,
            Res.string.bot_eagle_won,
            Res.string.bot_eagle_lost,
        ),
        0xFF4FC3F7,
    ),
    "lion" to BotLook(
        Res.string.bot_lion_name,
        BotPhrases(
            Res.string.bot_lion_line,
            Res.string.bot_lion_check,
            Res.string.bot_lion_won,
            Res.string.bot_lion_lost,
        ),
        0xFFFFD54F,
    ),
    "dragon" to BotLook(
        Res.string.bot_dragon_name,
        BotPhrases(
            Res.string.bot_dragon_line,
            Res.string.bot_dragon_check,
            Res.string.bot_dragon_won,
            Res.string.bot_dragon_lost,
        ),
        0xFF81C784,
    ),
    "robot" to BotLook(
        Res.string.bot_robot_name,
        BotPhrases(
            Res.string.bot_robot_line,
            Res.string.bot_robot_check,
            Res.string.bot_robot_won,
            Res.string.bot_robot_lost,
        ),
        0xFF7986CB,
    ),
)

/** A bot the UI does not know yet (a newer catalog) still gets a face instead of crashing. */
internal fun botUi(id: String, approxElo: Int): BotUi {
    val look = looks[id] ?: looks.getValue("robot")
    return BotUi(id, approxElo, look.name, look.phrases, Color(look.color))
}

@Composable
internal fun BotAvatar(bot: BotUi, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Box(modifier.size(size).background(bot.color, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(bot.name).take(1),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * AvatarStyle.TEXT_RATIO).sp,
        )
    }
}

private object AvatarStyle {
    /** Initial's size relative to the circle. */
    const val TEXT_RATIO = 0.45f
}

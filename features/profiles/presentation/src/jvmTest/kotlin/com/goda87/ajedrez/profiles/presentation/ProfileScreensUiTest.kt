package com.goda87.ajedrez.profiles.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.profiles.domain.NicknameProblem
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.presentation.resources.Res
import com.goda87.ajedrez.profiles.presentation.resources.profiles_error_taken
import com.goda87.ajedrez.profiles.presentation.resources.profiles_switch_from
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString

@OptIn(ExperimentalTestApi::class)
class ProfileScreensUiTest {
    @Test
    fun theSwitchButtonShowsWhoPlaysAndIsHiddenWithoutAPlayer() = runComposeUiTest {
        var active by mutableStateOf<PlayerProfile?>(
            PlayerProfile(ProfileId("ana"), "Ana", ProfileAvatar.QUEEN, ProfileColor.PURPLE, ProfileKind.CHILD),
        )
        var clicks = 0
        setContent { AppTheme { SwitchPlayerButton(active, onClick = { clicks++ }) } }
        val description = runBlocking { getString(Res.string.profiles_switch_from, "Ana") }
        onNodeWithContentDescription(description).performClick()
        assertEquals(1, clicks)
        active = null
        onNodeWithTag("switch_player_action").assertDoesNotExist()
    }

    @Test
    fun theWelcomeFormEditsEveryField() = runComposeUiTest {
        var form by mutableStateOf(ProfileFormUi())
        var created = 0
        setContent {
            AppTheme { WelcomeScreen(form, onChange = { form = ProfileFormUi(it) }, onCreate = { created++ }) }
        }
        onNodeWithTag("nickname").performTextInput("Ana")
        onNodeWithTag("avatar_QUEEN").performClick()
        onNodeWithTag("color_PURPLE").performClick()
        onNodeWithTag("kind_ADULT").performClick()
        onNodeWithTag("avatar_QUEEN").assertIsSelected()
        onNodeWithTag("create_profile").performClick()

        assertEquals(ProfileDraft("Ana", ProfileAvatar.QUEEN, ProfileColor.PURPLE, ProfileKind.ADULT), form.draft)
        assertEquals(1, created)
    }

    @Test
    fun aNicknameProblemIsExplained() = runComposeUiTest {
        setContent {
            AppTheme { WelcomeScreen(ProfileFormUi(ProfileDraft("Leo"), NicknameProblem.TAKEN), {}, {}) }
        }
        onNodeWithText(runBlocking { getString(Res.string.profiles_error_taken) }).assertExists()
    }

    @Test
    fun tappingAPlayerChoosesThem() = runComposeUiTest {
        val chosen = mutableListOf<ProfileId>()
        val profiles = listOf("a" to "Ana", "b" to "Leo").map { (id, name) ->
            PlayerProfile(
                ProfileId(id),
                name,
                ProfileAvatar.KNIGHT,
                ProfileColor.BLUE,
                ProfileKind.CHILD,
            )
        }
        setContent { AppTheme { WhoPlaysScreen(profiles, onChoose = { chosen += it }) } }
        onNodeWithText("Leo").assertExists()
        onNodeWithTag("who_b").performClick()
        assertEquals(listOf(ProfileId("b")), chosen)
    }
}

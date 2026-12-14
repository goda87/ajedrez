package com.goda87.ajedrez.parental

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.designsystem.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PinDialogUiTest {
    @Test
    fun creatingAPinSendsBothEntries() = runComposeUiTest {
        val sent = mutableListOf<Triple<String, String, String>>()
        setContent {
            AppTheme {
                PinDialog(
                    PinRequest(UnlockReason.ONLINE_SETTING, PinMode.CREATE, challenge = AdultChallenge(13, 7)),
                    PinDialogActions(onSubmit = { entry, again, challenge -> sent += Triple(entry, again, challenge) }),
                )
            }
        }
        onNodeWithTag("parental_challenge").performTextInput("91")
        onNodeWithTag("parental_pin").performTextInput("1234")
        onNodeWithTag("parental_pin_again").performTextInput("1243")
        onNodeWithTag("parental_ok").performClick()
        assertEquals(listOf(Triple("1234", "1243", "91")), sent)
        onAllNodesWithTag("parental_forgot").assertCountEquals(0)
    }

    @Test
    fun verifyingOffersTheForgottenPin() = runComposeUiTest {
        var forgot = 0
        setContent {
            AppTheme {
                PinDialog(
                    PinRequest(UnlockReason.EXTERNAL_LINK, PinMode.VERIFY, PinError.Wrong(triesLeft = 3)),
                    PinDialogActions(onForgot = { forgot++ }),
                )
            }
        }
        onNodeWithTag("parental_error").assertExists()
        onAllNodesWithTag("parental_pin_again").assertCountEquals(0)
        onAllNodesWithTag("parental_challenge").assertCountEquals(0)
        onNodeWithTag("parental_forgot").performClick()
        assertEquals(1, forgot)
    }
}

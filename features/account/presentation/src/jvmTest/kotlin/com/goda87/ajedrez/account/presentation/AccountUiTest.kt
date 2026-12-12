package com.goda87.ajedrez.account.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.designsystem.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AccountUiTest {
    @Test
    fun aDeviceOutsideTheAccountOffersBothWaysIn() = runComposeUiTest {
        val asked = mutableListOf<String>()
        setContent {
            AppTheme {
                AccountScreen(
                    AccountUiState.NotJoined,
                    actions = AccountActions(onRedeem = { asked += "redeem" }, onLinkDevice = { asked += "link" }),
                )
            }
        }
        onNodeWithTag("account_redeem").performClick()
        onNodeWithTag("account_link").performClick()
        assertEquals(listOf("redeem", "link"), asked)
    }

    @Test
    fun aChildrenOnlyDeviceCannotManageProfiles() = runComposeUiTest {
        val child = ChildRow("a", "Alba", "knight-red", LocalPlayer("1", "Alba", "knight-red"), true, emptySet())
        setContent { AppTheme { AccountScreen(AccountUiState.Joined(adultHere = false, children = listOf(child))) } }
        onNodeWithTag("account_child_a").assertExists()
        assertEquals(0, onAllNodes(hasText("Cambiar apodo")).fetchSemanticsNodes().size)
        onNodeWithTag("account_sign_out").assertExists()
    }

    @Test
    fun redeemingWaitsForTheTerms() = runComposeUiTest {
        var state by mutableStateOf(
            RedeemUiState(
                code = "TORRE",
                players = listOf(LocalPlayer("1", "Alba", "knight-red")),
                selected = setOf("1"),
            ),
        )
        setContent {
            AppTheme {
                RedeemScreen(state, actions = RedeemActions(onTermsChange = { state = state.copy(termsAccepted = it) }))
            }
        }
        onNodeWithTag("redeem_submit").assertIsNotEnabled()
        onNodeWithTag("redeem_terms").performClick()
        onNodeWithTag("redeem_submit").assertIsEnabled()
    }
}

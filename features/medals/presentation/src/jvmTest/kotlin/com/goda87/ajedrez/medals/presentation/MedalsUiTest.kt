package com.goda87.ajedrez.medals.presentation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.medals.domain.Medal
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class MedalsUiTest {
    @Test
    fun everyMedalIsListedWithTheStreak() = runComposeUiTest {
        setContent { AppTheme { MedalsScreen(MedalsUiState(2, 5, setOf(Medal.FIRST_LESSON)), onBack = {}) } }
        onNodeWithTag("medals_streak").assertExists()
        Medal.entries.forEach { medal ->
            onNode(hasScrollAction()).performScrollToNode(hasTestTag("medal_${medal.name}"))
            onNodeWithTag("medal_${medal.name}").assertExists()
        }
    }
}

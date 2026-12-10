package com.goda87.ajedrez.lessons.presentation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.chessboard.BoardUiState
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.lessons.domain.LessonCatalog
import com.goda87.ajedrez.lessons.domain.LessonProgress
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LessonsUiTest {
    @Test
    fun theListOpensALesson() = runComposeUiTest {
        var opened: String? = null
        setContent { AppTheme { LessonsScreen(LessonProgress(mapOf("rook" to 2)).items(), onOpen = { opened = it }) } }
        onNodeWithTag("lesson_bishop").performClick()
        assertEquals("bishop", opened)
    }

    @Test
    fun aFinishedLessonOffersTheNextOne() = runComposeUiTest {
        var next: String? = null
        setContent {
            AppTheme {
                LessonScreen(
                    LessonUiState.Playing(
                        lessonId = "rook",
                        step = 1,
                        steps = 2,
                        board = BoardUiState(LessonCatalog.lessons.first().steps.last().position),
                        status = LessonStatus.FINISHED,
                        stars = 3,
                        nextLessonId = "bishop",
                    ),
                    LessonActions(onNextLesson = { next = it }),
                    onBack = {},
                )
            }
        }
        onNodeWithTag("lesson_text").assertExists()
        onNodeWithTag("lesson_feedback").assertExists()
        onNodeWithTag("lesson_next_lesson").performScrollTo().performClick()
        assertEquals("bishop", next)
    }
}

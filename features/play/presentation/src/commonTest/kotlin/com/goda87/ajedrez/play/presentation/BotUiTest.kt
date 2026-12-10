package com.goda87.ajedrez.play.presentation

import kotlin.test.Test
import kotlin.test.assertEquals

class BotUiTest {
    private val ids = listOf("ant", "rabbit", "cat", "owl", "fox", "wolf", "bear", "eagle", "lion", "dragon", "robot")

    @Test
    fun everyCharacterHasItsOwnName() {
        val bots = ids.map { botUi(it, 0) }
        assertEquals(ids.size, bots.map { it.name }.toSet().size)
    }

    @Test
    fun everyCharacterHasItsOwnPhrases() {
        val phrases = ids.map { botUi(it, 0).phrases }
        listOf<(BotPhrases) -> Any>({ it.line }, { it.check }, { it.won }, { it.lost }).forEach { phrase ->
            assertEquals(ids.size, phrases.map(phrase).toSet().size)
        }
    }
}

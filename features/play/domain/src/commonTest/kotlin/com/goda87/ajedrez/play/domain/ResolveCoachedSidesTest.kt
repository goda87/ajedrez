package com.goda87.ajedrez.play.domain

import com.goda87.ajedrez.chess.Side
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest

class ResolveCoachedSidesTest {
    private val stored = mapOf(
        "ana" to CoachSettings.forChild,
        "leo" to CoachSettings(enabled = true, warnings = CoachWarnings.ALWAYS),
        "dad" to CoachSettings.forAdult,
    )
    private val repository = object : CoachSettingsRepository {
        override val settings = MutableStateFlow(CoachSettings.forChild)

        override suspend fun save(settings: CoachSettings) = Unit

        override suspend fun settingsOf(profileId: String): CoachSettings = stored.getValue(profileId)
    }
    private val resolve = ResolveCoachedSidesUseCase(repository)

    @Test
    fun againstABotThePersonsSideWithTheActiveSettings() = runTest {
        val game = LocalGame(opponent = Opponent.Bot("owl", Side.WHITE))
        assertEquals(mapOf(Side.BLACK to CoachSettings.forChild), resolve(game, CoachSettings.forChild))
        assertEquals(emptyMap(), resolve(game, CoachSettings.forAdult))
    }

    @Test
    fun inATwoPlayerGameEachProfileWithItsOwnSettings() = runTest {
        val children = LocalGame(players = Players(whiteProfile = "ana", blackProfile = "leo"))
        assertEquals(
            mapOf(Side.WHITE to stored.getValue("ana"), Side.BLACK to stored.getValue("leo")),
            resolve(children, CoachSettings.forAdult),
        )
    }

    @Test
    fun guestsAndPlayersWithTheCoachOffAreNotCoached() = runTest {
        val withDad = LocalGame(players = Players(whiteProfile = "dad", blackProfile = "ana"))
        assertEquals(mapOf(Side.BLACK to CoachSettings.forChild), resolve(withDad, CoachSettings.forChild))
        assertEquals(emptyMap(), resolve(LocalGame(players = Players(white = "Ana")), CoachSettings.forChild))
    }
}

package com.goda87.ajedrez.play.data

import com.goda87.ajedrez.chess.Game
import com.goda87.ajedrez.chess.GameResult
import com.goda87.ajedrez.chess.Position
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.play.domain.ArchivedGame
import com.goda87.ajedrez.play.domain.BotOutcome
import com.goda87.ajedrez.play.domain.LocalGame
import com.goda87.ajedrez.play.domain.Opponent
import com.goda87.ajedrez.play.domain.Players
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class StoredLocalGameRepositoryTest {
    private val store = InMemoryKeyValueStore()
    private val profiles = ActiveProfileOnly(null)

    private fun TestScope.repository() = StoredLocalGameRepository(
        store = store,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        logger = NoOpLogger,
        profiles = profiles,
        scope = backgroundScope,
    )

    private fun profile(id: String) =
        PlayerProfile(ProfileId(id), id, ProfileAvatar.KNIGHT, ProfileColor.BLUE, ProfileKind.CHILD)

    private fun game(vararg san: String): Game = san.fold(Game.new()) { g, m -> g.playSan(m) }

    @Test
    fun currentGameSurvivesARestart() = runTest {
        val saved = LocalGame(game("e4", "e5", "Nf3"), rotateBoard = false)
        repository().update { saved }
        assertEquals(saved, repository().current.value)
    }

    @Test
    fun saveIsWrittenEvenIfTheCallerIsCancelledRightAfterTheUpdate() = runTest {
        // The play screen observes `current` with collectLatest: the new value cancels the coroutine that saved it.
        val repository = repository()
        val saved = LocalGame(game("e4"))
        // Runs up to the switch to the IO dispatcher, then gets cancelled before the write is dispatched.
        val saving = launch(start = CoroutineStart.UNDISPATCHED) { repository.update { saved } }
        saving.cancel()
        advanceUntilIdle()
        assertEquals(saved, repository().current.value)
    }

    @Test
    fun botOpponentSurvivesARestart() = runTest {
        val saved = LocalGame(
            game("e4").resign(Side.WHITE),
            opponent = Opponent.Bot("owl", Side.BLACK),
            countedOutcome = BotOutcome.LOSS,
        )
        repository().update { saved }
        assertEquals(saved, repository().current.value)
    }

    @Test
    fun gamesSavedBeforeBotsAreAgainstAHuman() = runTest {
        store.putString("play.current", """{"game":{"initialFen":"${Position.START_FEN}","moves":["e2e4"]}}""")
        assertEquals(Opponent.Human, repository().current.value.opponent)
    }

    @Test
    fun manualResultsAndCustomStartsAreRestored() = runTest {
        val start = Position.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1")
        val resigned = LocalGame(Game.new(start).playSan("e4").resign(Side.BLACK))
        repository().update { resigned }
        val restored = repository().current.value
        assertEquals(GameResult.Resignation(Side.WHITE), restored.game.result)
        assertEquals(start, restored.game.initialPosition)
    }

    @Test
    fun corruptDataFallsBackToANewGame() = runTest {
        store.putString("play.current", "{not json")
        assertEquals(LocalGame(), repository().current.value)
        store.putString("play.current", """{"game":{"initialFen":"${Position.START_FEN}","moves":["e2e5"]}}""")
        assertEquals(LocalGame(), repository().current.value)
    }

    @Test
    fun playersNamesAreKeptWithTheCurrentGameAndInTheArchive() = runTest {
        val players = Players(white = "Ana", black = "Leo")
        repository().update { LocalGame(game("e4"), players = players) }
        assertEquals(players, repository().current.value.players)
        repository().archive(ArchivedGame(game("d4"), players))
        assertEquals(listOf(players), repository().archived().map { it.players })
    }

    @Test
    fun aTwoPlayerGameIsArchivedForBothProfilesButNotForGuestsOrDeletedProfiles() = runTest {
        profiles.profiles.value = listOf(profile("ana"), profile("leo"), profile("eva"))
        profiles.activeProfileId.value = ProfileId("ana")
        val repository = repository()
        val anaAndLeo = Players("Ana", "Leo", whiteProfile = "ana", blackProfile = "leo")
        repository.archive(ArchivedGame(game("e4"), anaAndLeo))
        repository.archive(ArchivedGame(game("d4"), Players(white = "Ana", whiteProfile = "ana")))
        repository.archive(ArchivedGame(game("c4"), Players(black = "Max", blackProfile = "deleted")))

        assertEquals(listOf(listOf("c4"), listOf("d4"), listOf("e4")), repository.archived().map { it.game.sanMoves })
        assertEquals(anaAndLeo, repository.archived().last().players)
        profiles.activeProfileId.value = ProfileId("leo")
        runCurrent()
        assertEquals(listOf(anaAndLeo), repository.archived().map { it.players })
        profiles.activeProfileId.value = ProfileId("eva")
        runCurrent()
        assertEquals(emptyList(), repository.archived())
        assertEquals(null, store.getString(ProfileId("deleted").scopedKey(PlayKeys.ARCHIVE)))
    }

    @Test
    fun gamesSavedBeforeNamesExistedHaveNoNames() = runTest {
        store.putString("play.current", """{"game":{"initialFen":"${Position.START_FEN}","moves":["e2e4"]}}""")
        assertEquals(Players(), repository().current.value.players)
    }

    @Test
    fun archiveKeepsMostRecentFirst() = runTest {
        val repo = repository()
        repo.archive(ArchivedGame(game("d4")))
        repo.archive(ArchivedGame(game("e4")))
        assertEquals(listOf(listOf("e4"), listOf("d4")), repo.archived().map { it.game.sanMoves })
    }

    @Test
    fun aMoveRacingASwitchOfProfileIsPlayedOnTheNewProfilesGame() = runTest {
        profiles.activeProfileId.value = ProfileId("ana")
        repository().update { LocalGame(game("e4")) }
        profiles.activeProfileId.value = ProfileId("leo")
        repository().update { LocalGame(game("d4")) }
        profiles.activeProfileId.value = ProfileId("ana")
        val repository = repository()
        runCurrent()
        profiles.activeProfileId.value = ProfileId("leo")
        // The switch is already reading Leo's game when the move arrives.
        launch { repository.update { it.copy(game = it.game.playSan("Nf6")) } }
        runCurrent()
        assertEquals(listOf("d4", "Nf6"), repository.current.value.game.sanMoves)
        profiles.activeProfileId.value = ProfileId("ana")
        assertEquals(listOf("e4"), repository().current.value.game.sanMoves)
    }

    @Test
    fun eachProfileHasItsOwnGameAndArchive() = runTest {
        profiles.activeProfileId.value = ProfileId("ana")
        val repository = repository()
        val anas = LocalGame(game("e4"))
        repository.update { anas }
        repository.archive(ArchivedGame(game("d4")))

        profiles.activeProfileId.value = ProfileId("leo")
        runCurrent() // the switch is collected in backgroundScope, which advanceUntilIdle ignores
        assertEquals(LocalGame(), repository.current.value)
        assertEquals(emptyList(), repository.archived())
        val leos = LocalGame(game("c4"))
        repository.update { leos }

        profiles.activeProfileId.value = ProfileId("ana")
        runCurrent()
        assertEquals(anas, repository.current.value)
        assertEquals(listOf(listOf("d4")), repository.archived().map { it.game.sanMoves })

        profiles.activeProfileId.value = ProfileId("leo")
        assertEquals(leos, repository().current.value)
    }

    @Test
    fun theFirstProfileAdoptsTheGamePlayedBeforeProfilesAndDeletingItDeletesItsGames() = runTest {
        val legacy = LocalGame(game("e4", "e5"))
        repository().update { legacy }
        repository().archive(ArchivedGame(game("d4")))
        val data = PlayProfileData(store, StandardTestDispatcher(testScheduler))
        val ana = ProfileId("ana")

        data.adoptUnownedData(ana)
        assertEquals(LocalGame(), repository().current.value)
        profiles.activeProfileId.value = ana
        assertEquals(legacy, repository().current.value)
        assertEquals(1, repository().archived().size)

        data.deleteDataOf(ana)
        assertEquals(LocalGame(), repository().current.value)
        assertEquals(emptyList(), repository().archived())
    }
}

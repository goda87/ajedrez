package com.goda87.ajedrez.review.data

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.coach.GameAnalysis
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.MoveVerdict
import com.goda87.ajedrez.logging.NoOpLogger
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.storage.InMemoryKeyValueStore
import com.goda87.ajedrez.storage.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class StoredReviewRepositoryTest {
    private val store = InMemoryKeyValueStore()
    private val profiles = ActiveProfileOnly(ProfileId("ana"))

    private fun TestScope.repository() = StoredReviewRepository(
        store = store,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        logger = NoOpLogger,
        profiles = profiles,
    )

    private fun move(uci: String) = requireNotNull(Move.parseUci(uci))

    private val analysis = GameAnalysis(
        Side.BLACK,
        listOf(
            MoveVerdict(move("e7e5"), MoveClass.BEST, move("e7e5"), 48.5, 48.5),
            MoveVerdict(move("g1f3"), MoveClass.BLUNDER, null, 52.0, 20.25),
            MoveVerdict(move("a7a8q"), MoveClass.MISSED_WIN, move("b7b8q"), 99.0, 60.0),
        ),
    )

    @Test
    fun keepsAnalysesAcrossRestartsPerProfile() = runTest {
        repository().save("game1", analysis)
        assertEquals(analysis, repository().cached("game1"))
        assertNull(repository().cached("game2"))

        profiles.activeProfileId.value = ProfileId("leo")
        assertNull(repository().cached("game1"))
    }

    @Test
    fun keepsOnlyTheNewestFifty() = runTest {
        val repository = repository()
        repeat(52) { repository.save("game$it", analysis) }
        assertNull(repository.cached("game0"))
        assertNull(repository.cached("game1"))
        assertEquals(analysis, repository.cached("game2"))
        // Saving an old one again makes it the newest.
        repository.save("game2", analysis)
        repository.save("game52", analysis)
        assertEquals(analysis, repository.cached("game2"))
        assertNull(repository.cached("game3"))
    }

    @Test
    fun unreadableDataIsAnalysedAgain() = runTest {
        store.putString(ProfileId("ana").scopedKey(ReviewKeys.ANALYSES), "{not json")
        assertNull(repository().cached("game1"))
        store.putString(
            ProfileId("ana").scopedKey(ReviewKeys.ANALYSES),
            """{"game1":{"initialSide":"WHITE","verdicts":""" +
                """[{"move":"zz","classification":"BEST","winBefore":1,"winAfter":1}]}}""",
        )
        assertNull(repository().cached("game1"))
        repository().save("game2", analysis)
        assertEquals(analysis, repository().cached("game2"))
    }

    @Test
    fun aDeletedProfileTakesItsReviewsWithIt() = runTest {
        repository().save("game1", analysis)
        ReviewProfileData(store, StandardTestDispatcher(testScheduler)).deleteDataOf(ProfileId("ana"))
        assertNull(repository().cached("game1"))
    }

    @Test
    fun aFullStoreOnlyCostsTheCache() = runTest {
        val full = object : KeyValueStore by store {
            override fun putString(key: String, value: String) = error("QuotaExceededError")
        }
        val repository = StoredReviewRepository(full, StandardTestDispatcher(testScheduler), NoOpLogger, profiles)
        repository.save("game1", analysis)
        assertNull(repository.cached("game1"))
    }
}

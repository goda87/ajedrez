package com.goda87.ajedrez.review.data

import com.goda87.ajedrez.chess.Move
import com.goda87.ajedrez.chess.Side
import com.goda87.ajedrez.coach.GameAnalysis
import com.goda87.ajedrez.coach.MoveClass
import com.goda87.ajedrez.coach.MoveVerdict
import com.goda87.ajedrez.coroutines.IoDispatcher
import com.goda87.ajedrez.logging.Logger
import com.goda87.ajedrez.profiles.domain.ProfileDataOwner
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileRepository
import com.goda87.ajedrez.profiles.domain.scopedKey
import com.goda87.ajedrez.review.domain.ReviewRepository
import com.goda87.ajedrez.storage.KeyValueStore
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Keys of the review feature, scoped per profile. */
internal object ReviewKeys {
    const val ANALYSES = "review.analyses"
    val all = listOf(ANALYSES)
}

@Serializable
internal data class StoredAnalysisDto(val initialSide: String, val verdicts: List<StoredVerdictDto>)

/** [classification] is a `MoveClass` name; moves are UCI. */
@Serializable
internal data class StoredVerdictDto(
    val move: String,
    val classification: String,
    val best: String? = null,
    val winBefore: Double,
    val winAfter: Double,
)

/**
 * The active profile's analyses, newest last, as one JSON map under its scoped key. Keeps as many as the archive
 * keeps games, so every archived game can have its review. Unreadable data is logged and analysed again.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class StoredReviewRepository(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: Logger,
    private val profiles: ProfileRepository,
) : ReviewRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    override suspend fun cached(gameKey: String): GameAnalysis? = withContext(ioDispatcher) {
        read(profiles.activeProfileId.value)[gameKey]?.let { dto ->
            try {
                dto.toAnalysis()
            } catch (
                @Suppress("TooGenericExceptionCaught") error: Exception,
            ) {
                logger.error(TAG, "Discarding an unreadable analysis", error)
                null
            }
        }
    }

    override suspend fun save(gameKey: String, analysis: GameAnalysis) {
        val owner = profiles.activeProfileId.value
        withContext(ioDispatcher + NonCancellable) {
            mutex.withLock {
                val analyses = LinkedHashMap(read(owner))
                analyses.remove(gameKey)
                analyses[gameKey] = analysis.toDto()
                while (analyses.size > MAX_ANALYSES) analyses.remove(analyses.keys.first())
                // A cache: a write that fails (a full localStorage on the web) costs a second analysis later, never
                // the analysis just made.
                try {
                    store.putString(
                        owner.scopedKey(ReviewKeys.ANALYSES),
                        json.encodeToString<Map<String, StoredAnalysisDto>>(analyses),
                    )
                } catch (
                    @Suppress("TooGenericExceptionCaught") error: Exception,
                ) {
                    logger.error(TAG, "Could not cache an analysis", error)
                }
            }
        }
    }

    private fun read(owner: ProfileId?): Map<String, StoredAnalysisDto> {
        val stored = store.getString(owner.scopedKey(ReviewKeys.ANALYSES)) ?: return emptyMap()
        return try {
            json.decodeFromString<Map<String, StoredAnalysisDto>>(stored)
        } catch (
            @Suppress("TooGenericExceptionCaught") error: Exception,
        ) {
            logger.error(TAG, "Discarding unreadable analyses", error)
            emptyMap()
        }
    }

    private companion object {
        const val TAG = "StoredReviewRepository"

        /** As many as the play feature archives. */
        const val MAX_ANALYSES = 50
    }
}

private fun GameAnalysis.toDto() = StoredAnalysisDto(
    initialSide = initialSide.name,
    verdicts = verdicts.map {
        StoredVerdictDto(it.move.uci, it.classification.name, it.bestMove?.uci, it.winBefore, it.winAfter)
    },
)

private fun StoredAnalysisDto.toAnalysis() = GameAnalysis(
    initialSide = Side.valueOf(initialSide),
    verdicts = verdicts.map { dto ->
        MoveVerdict(
            move = requireNotNull(Move.parseUci(dto.move)) { "Bad move ${dto.move}" },
            classification = MoveClass.valueOf(dto.classification),
            bestMove = dto.best?.let(Move::parseUci),
            winBefore = dto.winBefore,
            winAfter = dto.winAfter,
        )
    },
)

/** A deleted profile's reviews go with it; reviews made before profiles existed go to the first one. */
@Inject
@ContributesIntoSet(AppScope::class)
internal class ReviewProfileData(
    private val store: KeyValueStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ProfileDataOwner {
    override suspend fun adoptUnownedData(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        ReviewKeys.all.forEach { key ->
            store.getString(key)?.let { value ->
                store.putString(id.scopedKey(key), value)
                store.remove(key)
            }
        }
    }

    override suspend fun deleteDataOf(id: ProfileId) = withContext(ioDispatcher + NonCancellable) {
        ReviewKeys.all.forEach { store.remove(id.scopedKey(it)) }
    }
}

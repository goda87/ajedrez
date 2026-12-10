package com.goda87.ajedrez.lessons.domain

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.StateFlow

/** Stars won per lesson id (1–3); a lesson not in the map was never finished. */
public data class LessonProgress(val stars: Map<String, Int> = emptyMap())

/** The active profile's lessons; follows the active profile. */
public interface LessonProgressRepository {
    public val progress: StateFlow<LessonProgress>

    /** Replaces the progress with [transform] of the active profile's current one. */
    public suspend fun update(transform: (LessonProgress) -> LessonProgress)
}

@Inject
public class ObserveLessonProgressUseCase(private val repository: LessonProgressRepository) {
    public operator fun invoke(): StateFlow<LessonProgress> = repository.progress
}

/** A finished lesson keeps its best result: doing it again never takes stars away. */
@Inject
public class FinishLessonUseCase(private val repository: LessonProgressRepository) {
    public suspend operator fun invoke(lessonId: String, stars: Int) {
        repository.update { progress ->
            val best = maxOf(progress.stars[lessonId] ?: 0, stars.coerceIn(1, Stars.MAX))
            progress.copy(stars = progress.stars + (lessonId to best))
        }
    }
}

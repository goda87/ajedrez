package com.goda87.ajedrez.puzzles.domain

import dev.zacsweers.metro.Inject
import kotlin.random.Random
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate

/** The puzzle of [date], and whether it was solved. */
public data class DailyPuzzle(val date: LocalDate, val puzzleId: String, val solved: Boolean = false)

/** A player's puzzles: rating, what was seen lately (not shown again soon), best streak, the daily one. */
public data class PuzzleProgress(
    val rating: PuzzleRating = PuzzleRating(),
    /** Most recent last; at most [RECENT] ids. */
    val recent: List<String> = emptyList(),
    val solved: Int = 0,
    val bestStreak: Int = 0,
    val daily: DailyPuzzle? = null,
    /** The highest rating reached: a level once reached is kept (the level medals), even if the rating drops. */
    val peakRating: Double = rating.rating,
) {
    public companion object {
        public const val RECENT: Int = 300
    }
}

/** The active profile's puzzle progress; follows the active profile. */
public interface PuzzleProgressRepository {
    public val progress: StateFlow<PuzzleProgress>

    /** Replaces the progress with [transform] of the active profile's current one. */
    public suspend fun update(transform: (PuzzleProgress) -> PuzzleProgress)
}

/** Today's date where the device is, for the daily puzzle. */
public fun interface Today {
    public fun date(): LocalDate
}

/** The ways to practise (plan 4). */
public sealed interface PuzzleMode {
    /** The same puzzle all day, at the player's level when the day started. */
    public data object Daily : PuzzleMode

    /** One after another at the player's level, changing the rating. */
    public data object Rated : PuzzleMode

    /** Like [Rated], one theme only. */
    public data class Theme(val theme: PuzzleTheme) : PuzzleMode

    /** Easy first, a bit harder each time, until the first miss; no rating, no clock. */
    public data object Streak : PuzzleMode
}

/** Which puzzle comes next. Pure: the book, the progress and the random source are given. */
public object PuzzlePicker {
    /** Puzzles within this many points of the target are picked at random. */
    public const val WINDOW: Int = 75
    public const val STREAK_START: Int = 400
    public const val STREAK_STEP: Int = 40

    /** The puzzle nearest [target] (at random among those within [WINDOW]), not seen lately, matching [theme]. */
    public fun near(
        book: PuzzleBook,
        target: Int,
        recent: Collection<String>,
        theme: PuzzleTheme? = null,
        random: Random = Random,
    ): Puzzle? {
        val seen = recent.toSet()
        val candidates = book.puzzles.filter { (theme == null || theme in it.themes) && it.id !in seen }
            .ifEmpty { book.puzzles.filter { theme == null || theme in it.themes } }
        if (candidates.isEmpty()) return null
        val close = candidates.filter { kotlin.math.abs(it.rating - target) <= WINDOW }
        return if (close.isNotEmpty()) {
            close.random(random)
        } else {
            candidates.minBy {
                kotlin.math.abs(it.rating - target)
            }
        }
    }

    /** The target of the next puzzle in a streak of [solved] puzzles so far. */
    public fun streakTarget(solved: Int): Int = STREAK_START + solved * STREAK_STEP
}

@Inject
public class ObservePuzzleProgressUseCase(private val repository: PuzzleProgressRepository) {
    public operator fun invoke(): StateFlow<PuzzleProgress> = repository.progress
}

/**
 * Today's puzzle for the active player: the one already chosen today, or a new one near their rating, remembered so
 * it stays the same all day.
 */
@Inject
public class DailyPuzzleUseCase(private val repository: PuzzleProgressRepository, private val today: Today) {
    public suspend operator fun invoke(book: PuzzleBook, random: Random = Random): DailyPuzzle? {
        val date = today.date()

        fun chosenToday(progress: PuzzleProgress) =
            progress.daily?.takeIf { it.date == date && book.byId(it.puzzleId) != null }
        chosenToday(repository.progress.value)?.let { return it }
        var daily: DailyPuzzle? = null
        repository.update { progress ->
            val chosen = chosenToday(progress)
                ?: PuzzlePicker.near(book, progress.rating.rating.toInt(), progress.recent, random = random)
                    ?.let { DailyPuzzle(date, it.id) }
            daily = chosen
            if (chosen == null) progress else progress.copy(daily = chosen)
        }
        return daily
    }
}

/**
 * Records how a puzzle went: at its first mistake (or when the answer is shown), and when it is finished. [Rated],
 * [Theme] and [Daily] change the rating ([PuzzleAttempt.isClean] counts as solved) once per puzzle, the first time
 * it is recorded: a miss stays a miss even if the child leaves and tries again, and the daily puzzle cannot be
 * replayed for points. A [Streak] only remembers the best streak, passed as [streak]. A solved puzzle counts once;
 * the daily one, once a day.
 */
@Inject
public class RecordPuzzleUseCase(private val repository: PuzzleProgressRepository) {
    public suspend operator fun invoke(attempt: PuzzleAttempt, mode: PuzzleMode, streak: Int = 0) {
        val puzzle = attempt.puzzle
        val rated = mode !is PuzzleMode.Streak
        val clean = attempt.isClean
        repository.update { progress ->
            val firstTime = puzzle.id !in progress.recent
            val daily = progress.daily?.takeIf { mode == PuzzleMode.Daily && it.puzzleId == puzzle.id }
            val dailyAgain = daily?.solved == true
            val rating = if (rated && firstTime) progress.rating.after(puzzle.rating, clean) else progress.rating
            progress.copy(
                rating = rating,
                peakRating = maxOf(progress.peakRating, rating.rating),
                recent = (progress.recent - puzzle.id + puzzle.id).takeLast(PuzzleProgress.RECENT),
                solved = progress.solved + if (attempt.isSolved && !dailyAgain) 1 else 0,
                bestStreak = maxOf(progress.bestStreak, streak),
                daily = if (daily != null && attempt.isSolved) daily.copy(solved = true) else progress.daily,
            )
        }
    }
}

package com.goda87.ajedrez.medals.domain

/** What medals are earned with: the player's lessons, puzzles and practice days. */
public data class MedalFacts(
    val lessonsFinished: Int = 0,
    val lessonsTotal: Int = 0,
    /** Lessons finished with three stars. */
    val perfectLessons: Int = 0,
    val puzzlesSolved: Int = 0,
    val bestPuzzleStreak: Int = 0,
    val puzzleRating: Int = 0,
    val bestPracticeStreak: Int = 0,
)

/** Milestones (plan 4): no comparisons with anyone, only the child's own progress. */
public enum class Medal(internal val earned: (MedalFacts) -> Boolean) {
    FIRST_LESSON({ it.lessonsFinished >= 1 }),
    HALF_THE_LESSONS({ it.lessonsTotal > 0 && it.lessonsFinished * 2 >= it.lessonsTotal }),
    ALL_THE_LESSONS({ it.lessonsTotal > 0 && it.lessonsFinished >= it.lessonsTotal }),
    ALL_THE_STARS({ it.lessonsTotal > 0 && it.perfectLessons >= it.lessonsTotal }),
    PUZZLES_10({ it.puzzlesSolved >= Thresholds.PUZZLES_FEW }),
    PUZZLES_50({ it.puzzlesSolved >= Thresholds.PUZZLES_SOME }),
    PUZZLES_200({ it.puzzlesSolved >= Thresholds.PUZZLES_MANY }),
    PUZZLES_1000({ it.puzzlesSolved >= Thresholds.PUZZLES_LOTS }),
    STREAK_5({ it.bestPuzzleStreak >= Thresholds.STREAK_SHORT }),
    STREAK_10({ it.bestPuzzleStreak >= Thresholds.STREAK_MEDIUM }),
    STREAK_20({ it.bestPuzzleStreak >= Thresholds.STREAK_LONG }),
    LEVEL_800({ it.puzzleRating >= Thresholds.LEVEL_1 }),
    LEVEL_1000({ it.puzzleRating >= Thresholds.LEVEL_2 }),
    LEVEL_1200({ it.puzzleRating >= Thresholds.LEVEL_3 }),
    LEVEL_1500({ it.puzzleRating >= Thresholds.LEVEL_4 }),
    DAYS_3({ it.bestPracticeStreak >= Thresholds.DAYS_FEW }),
    DAYS_7({ it.bestPracticeStreak >= Thresholds.DAYS_WEEK }),
    DAYS_30({ it.bestPracticeStreak >= Thresholds.DAYS_MONTH }),
    ;

    public companion object {
        public fun earnedWith(facts: MedalFacts): Set<Medal> = entries.filter { it.earned(facts) }.toSet()
    }
}

private object Thresholds {
    const val PUZZLES_FEW = 10
    const val PUZZLES_SOME = 50
    const val PUZZLES_MANY = 200
    const val PUZZLES_LOTS = 1000
    const val STREAK_SHORT = 5
    const val STREAK_MEDIUM = 10
    const val STREAK_LONG = 20
    const val LEVEL_1 = 800
    const val LEVEL_2 = 1000
    const val LEVEL_3 = 1200
    const val LEVEL_4 = 1500
    const val DAYS_FEW = 3
    const val DAYS_WEEK = 7
    const val DAYS_MONTH = 30
}

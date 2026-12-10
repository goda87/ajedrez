package com.goda87.ajedrez.medals.domain

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** The days the active player practised (a puzzle or a lesson), oldest first, each once. */
public interface PracticeRepository {
    public val days: StateFlow<List<LocalDate>>

    public suspend fun record(day: LocalDate)
}

/** Today's date where the device is. */
public fun interface PracticeClock {
    public fun today(): LocalDate
}

/** Today's date while it is observed: now, and again each time a new day starts. */
public fun interface DayChanges {
    public fun days(): Flow<LocalDate>
}

/**
 * Days in a row, with rest days (plan 4, "sin patrones oscuros"): one day off between two practice days keeps the
 * streak; two in a row end it. Only practice days count.
 */
public object PracticeStreak {
    /** The most days a gap may span between two practice days of the same streak: one rest day. */
    private const val MAX_GAP = 2

    /** The streak that is still alive today: it ends if the last practice day is more than a rest day ago. */
    public fun current(days: List<LocalDate>, today: LocalDate): Int {
        val last = days.lastOrNull() ?: return 0
        if (last.daysUntil(today) > MAX_GAP) return 0
        return chains(days).last()
    }

    public fun best(days: List<LocalDate>): Int = chains(days).maxOrNull() ?: 0

    private fun chains(days: List<LocalDate>): List<Int> {
        if (days.isEmpty()) return emptyList()
        val chains = mutableListOf(1)
        days.zipWithNext().forEach { (a, b) ->
            if (a.daysUntil(b) <= MAX_GAP) chains[chains.lastIndex] = chains.last() + 1 else chains += 1
        }
        return chains
    }
}

@Inject
public class ObservePracticeUseCase(private val repository: PracticeRepository) {
    public operator fun invoke(): StateFlow<List<LocalDate>> = repository.days
}

/**
 * The practice streak alive today. It follows the date too: a screen left open past the end of a streak shows it
 * ended, without waiting for some practice to happen.
 */
@Inject
public class ObservePracticeStreakUseCase(
    private val repository: PracticeRepository,
    private val clock: PracticeClock,
    private val dayChanges: DayChanges,
) {
    public operator fun invoke(): Flow<Int> =
        combine(repository.days, dayChanges.days()) { days, today -> PracticeStreak.current(days, today) }

    /** The streak right now, for a screen's first frame. */
    public fun now(): Int = PracticeStreak.current(repository.days.value, clock.today())
}

/** Marks today as a practice day; called when a puzzle or a lesson step is finished. */
@Inject
public class RecordPracticeUseCase(private val repository: PracticeRepository, private val clock: PracticeClock) {
    public suspend operator fun invoke() {
        val today = clock.today()
        if (repository.days.value.lastOrNull() != today) repository.record(today)
    }
}

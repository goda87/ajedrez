package com.goda87.ajedrez.medals.presentation

import com.goda87.ajedrez.medals.domain.Medal
import com.goda87.ajedrez.medals.presentation.resources.Res
import com.goda87.ajedrez.medals.presentation.resources.medal_ALL_THE_LESSONS
import com.goda87.ajedrez.medals.presentation.resources.medal_ALL_THE_LESSONS_how
import com.goda87.ajedrez.medals.presentation.resources.medal_ALL_THE_STARS
import com.goda87.ajedrez.medals.presentation.resources.medal_ALL_THE_STARS_how
import com.goda87.ajedrez.medals.presentation.resources.medal_DAYS_3
import com.goda87.ajedrez.medals.presentation.resources.medal_DAYS_30
import com.goda87.ajedrez.medals.presentation.resources.medal_DAYS_30_how
import com.goda87.ajedrez.medals.presentation.resources.medal_DAYS_3_how
import com.goda87.ajedrez.medals.presentation.resources.medal_DAYS_7
import com.goda87.ajedrez.medals.presentation.resources.medal_DAYS_7_how
import com.goda87.ajedrez.medals.presentation.resources.medal_FIRST_LESSON
import com.goda87.ajedrez.medals.presentation.resources.medal_FIRST_LESSON_how
import com.goda87.ajedrez.medals.presentation.resources.medal_HALF_THE_LESSONS
import com.goda87.ajedrez.medals.presentation.resources.medal_HALF_THE_LESSONS_how
import com.goda87.ajedrez.medals.presentation.resources.medal_LEVEL_1000
import com.goda87.ajedrez.medals.presentation.resources.medal_LEVEL_1000_how
import com.goda87.ajedrez.medals.presentation.resources.medal_LEVEL_1200
import com.goda87.ajedrez.medals.presentation.resources.medal_LEVEL_1200_how
import com.goda87.ajedrez.medals.presentation.resources.medal_LEVEL_1500
import com.goda87.ajedrez.medals.presentation.resources.medal_LEVEL_1500_how
import com.goda87.ajedrez.medals.presentation.resources.medal_LEVEL_800
import com.goda87.ajedrez.medals.presentation.resources.medal_LEVEL_800_how
import com.goda87.ajedrez.medals.presentation.resources.medal_PUZZLES_10
import com.goda87.ajedrez.medals.presentation.resources.medal_PUZZLES_1000
import com.goda87.ajedrez.medals.presentation.resources.medal_PUZZLES_1000_how
import com.goda87.ajedrez.medals.presentation.resources.medal_PUZZLES_10_how
import com.goda87.ajedrez.medals.presentation.resources.medal_PUZZLES_200
import com.goda87.ajedrez.medals.presentation.resources.medal_PUZZLES_200_how
import com.goda87.ajedrez.medals.presentation.resources.medal_PUZZLES_50
import com.goda87.ajedrez.medals.presentation.resources.medal_PUZZLES_50_how
import com.goda87.ajedrez.medals.presentation.resources.medal_STREAK_10
import com.goda87.ajedrez.medals.presentation.resources.medal_STREAK_10_how
import com.goda87.ajedrez.medals.presentation.resources.medal_STREAK_20
import com.goda87.ajedrez.medals.presentation.resources.medal_STREAK_20_how
import com.goda87.ajedrez.medals.presentation.resources.medal_STREAK_5
import com.goda87.ajedrez.medals.presentation.resources.medal_STREAK_5_how
import org.jetbrains.compose.resources.StringResource

/** A medal's name and how to earn it. */
internal val Medal.texts: Pair<StringResource, StringResource>
    get() = when (this) {
        Medal.FIRST_LESSON -> Res.string.medal_FIRST_LESSON to Res.string.medal_FIRST_LESSON_how
        Medal.HALF_THE_LESSONS -> Res.string.medal_HALF_THE_LESSONS to Res.string.medal_HALF_THE_LESSONS_how
        Medal.ALL_THE_LESSONS -> Res.string.medal_ALL_THE_LESSONS to Res.string.medal_ALL_THE_LESSONS_how
        Medal.ALL_THE_STARS -> Res.string.medal_ALL_THE_STARS to Res.string.medal_ALL_THE_STARS_how
        Medal.PUZZLES_10 -> Res.string.medal_PUZZLES_10 to Res.string.medal_PUZZLES_10_how
        Medal.PUZZLES_50 -> Res.string.medal_PUZZLES_50 to Res.string.medal_PUZZLES_50_how
        Medal.PUZZLES_200 -> Res.string.medal_PUZZLES_200 to Res.string.medal_PUZZLES_200_how
        Medal.PUZZLES_1000 -> Res.string.medal_PUZZLES_1000 to Res.string.medal_PUZZLES_1000_how
        Medal.STREAK_5 -> Res.string.medal_STREAK_5 to Res.string.medal_STREAK_5_how
        Medal.STREAK_10 -> Res.string.medal_STREAK_10 to Res.string.medal_STREAK_10_how
        Medal.STREAK_20 -> Res.string.medal_STREAK_20 to Res.string.medal_STREAK_20_how
        Medal.LEVEL_800 -> Res.string.medal_LEVEL_800 to Res.string.medal_LEVEL_800_how
        Medal.LEVEL_1000 -> Res.string.medal_LEVEL_1000 to Res.string.medal_LEVEL_1000_how
        Medal.LEVEL_1200 -> Res.string.medal_LEVEL_1200 to Res.string.medal_LEVEL_1200_how
        Medal.LEVEL_1500 -> Res.string.medal_LEVEL_1500 to Res.string.medal_LEVEL_1500_how
        Medal.DAYS_3 -> Res.string.medal_DAYS_3 to Res.string.medal_DAYS_3_how
        Medal.DAYS_7 -> Res.string.medal_DAYS_7 to Res.string.medal_DAYS_7_how
        Medal.DAYS_30 -> Res.string.medal_DAYS_30 to Res.string.medal_DAYS_30_how
    }

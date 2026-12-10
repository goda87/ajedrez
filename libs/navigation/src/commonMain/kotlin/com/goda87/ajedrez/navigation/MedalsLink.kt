package com.goda87.ajedrez.navigation

import androidx.navigation3.runtime.NavKey

/**
 * The medals screen, for the lessons and puzzles homes to open without importing its route. Bound by the medals
 * feature.
 */
public fun interface MedalsLink {
    public fun route(): NavKey
}

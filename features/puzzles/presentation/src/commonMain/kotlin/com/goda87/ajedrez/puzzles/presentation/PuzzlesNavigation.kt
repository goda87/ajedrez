package com.goda87.ajedrez.puzzles.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.navigation.MedalsLink
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.navigation.TopLevelDestination
import com.goda87.ajedrez.puzzles.domain.PuzzleMode
import com.goda87.ajedrez.puzzles.domain.PuzzleTheme
import com.goda87.ajedrez.puzzles.presentation.resources.Res
import com.goda87.ajedrez.puzzles.presentation.resources.puzzles_tab
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** The "Problemas" tab: the player's level and the ways to practise. */
@Serializable
public data object PuzzlesRoute : NavKey

/** Solving puzzles in one mode. [mode] is a [PuzzleMode] key; [theme] a [PuzzleTheme] key for theme mode. */
@Serializable
public data class PuzzleRoute(val mode: String, val theme: String? = null) : NavKey {
    internal val puzzleMode: PuzzleMode
        get() = when (mode) {
            DAILY -> PuzzleMode.Daily
            STREAK -> PuzzleMode.Streak
            THEME -> theme?.let(PuzzleTheme::of)?.let(PuzzleMode::Theme) ?: PuzzleMode.Rated
            else -> PuzzleMode.Rated
        }

    internal companion object {
        const val DAILY = "daily"
        const val RATED = "rated"
        const val THEME = "theme"
        const val STREAK = "streak"

        fun of(mode: PuzzleMode): PuzzleRoute = when (mode) {
            PuzzleMode.Daily -> PuzzleRoute(DAILY)
            PuzzleMode.Rated -> PuzzleRoute(RATED)
            is PuzzleMode.Theme -> PuzzleRoute(THEME, mode.theme.key)
            PuzzleMode.Streak -> PuzzleRoute(STREAK)
        }
    }
}

@Inject
@ContributesIntoSet(AppScope::class)
internal class PuzzlesSubgraph(private val medalsLink: MedalsLink) : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.puzzlesHomeScreen(navigator, medalsLink)
        scope.puzzleScreen(navigator)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(PuzzlesRoute::class)
            subclass(PuzzleRoute::class)
        }
    }
}

/** Between "Jugar" (0) and "Ajustes" (100). */
@ContributesTo(AppScope::class)
@BindingContainer
public object PuzzlesTabModule {
    @Provides
    @IntoSet
    internal fun providePuzzlesTab(): TopLevelDestination = TopLevelDestination(
        route = PuzzlesRoute,
        label = Res.string.puzzles_tab,
        icon = Icons.Outlined.Star,
        selectedIcon = Icons.Filled.Star,
        order = 50,
    )
}

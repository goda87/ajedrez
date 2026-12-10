package com.goda87.ajedrez.lessons.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Info
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.lessons.presentation.resources.Res
import com.goda87.ajedrez.lessons.presentation.resources.lessons_tab
import com.goda87.ajedrez.navigation.MedalsLink
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SubgraphContributor
import com.goda87.ajedrez.navigation.TopLevelDestination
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

/** The "Aprender" tab: the lessons and their stars. */
@Serializable
public data object LessonsRoute : NavKey

@Serializable
public data class LessonRoute(val lessonId: String) : NavKey

@Inject
@ContributesIntoSet(AppScope::class)
internal class LessonsSubgraph(private val medalsLink: MedalsLink) : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.lessonsScreen(navigator, medalsLink)
        scope.lessonScreen(navigator)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(LessonsRoute::class)
            subclass(LessonRoute::class)
        }
    }
}

/** After "Jugar" (0) and before "Problemas" (50): learning the moves comes before solving puzzles. */
@ContributesTo(AppScope::class)
@BindingContainer
public object LessonsTabModule {
    @Provides
    @IntoSet
    internal fun provideLessonsTab(): TopLevelDestination = TopLevelDestination(
        route = LessonsRoute,
        label = Res.string.lessons_tab,
        icon = Icons.Outlined.Info,
        selectedIcon = Icons.Filled.Info,
        order = 25,
    )
}

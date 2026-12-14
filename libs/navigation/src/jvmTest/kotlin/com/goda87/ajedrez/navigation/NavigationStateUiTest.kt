package com.goda87.ajedrez.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation3.runtime.NavKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

@OptIn(ExperimentalTestApi::class)
class NavigationStateUiTest {
    @Serializable
    private data object Play : NavKey

    @Serializable
    private data object Online : NavKey

    @Serializable
    private data object Puzzles : NavKey

    @Serializable
    private data object Settings : NavKey

    @Serializable
    private data class Detail(val id: Int) : NavKey

    private val module = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(Play::class)
            subclass(Online::class)
            subclass(Puzzles::class)
            subclass(Settings::class)
            subclass(Detail::class)
        }
    }

    /** The online tab sits between two others: switching it must not shuffle the stacks around it. */
    @Test
    fun togglingAMiddleTabKeepsEveryOtherTabsStackAndSelection() = runComposeUiTest {
        var tabs by mutableStateOf(linkedSetOf<NavKey>(Play, Puzzles, Settings))
        lateinit var state: NavigationState
        setContent {
            state = rememberNavigationState(Play, tabs, NavKeySerializer, module)
        }
        runOnIdle {
            val navigator = Navigator(state)
            navigator.navigate(Puzzles)
            navigator.navigate(Detail(1))
            navigator.navigate(Settings)
            navigator.navigate(Detail(2))
        }

        tabs = linkedSetOf(Play, Online, Puzzles, Settings)
        runOnIdle {
            assertEquals(listOf<NavKey>(Online), state.backStacks.getValue(Online).toList())
            assertEquals(listOf(Puzzles, Detail(1)), state.backStacks.getValue(Puzzles).toList())
            assertEquals(listOf(Settings, Detail(2)), state.backStacks.getValue(Settings).toList())
            assertEquals(Settings, state.topLevelRoute)
            Navigator(state).navigate(Online)
            Navigator(state).navigate(Detail(3))
        }

        tabs = linkedSetOf(Play, Puzzles, Settings)
        runOnIdle {
            assertEquals(listOf(Puzzles, Detail(1)), state.backStacks.getValue(Puzzles).toList())
            assertEquals(listOf(Settings, Detail(2)), state.backStacks.getValue(Settings).toList())
            // The selected tab disappeared, so the start tab takes over.
            assertEquals(Play, state.topLevelRoute)
        }
    }
}

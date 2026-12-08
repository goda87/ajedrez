package com.goda87.ajedrez.navigation

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlin.test.Test
import kotlin.test.assertEquals

class NavigatorTest {
    private data object TabA : NavKey

    private data object TabB : NavKey

    private data class Detail(val id: Int) : NavKey

    private val state = NavigationState(
        startRoute = TabA,
        topLevelRoute = mutableStateOf<NavKey>(TabA),
        backStacks = mapOf<NavKey, NavBackStack<NavKey>>(
            TabA to NavBackStack(TabA),
            TabB to NavBackStack(TabB),
        ),
    )
    private val navigator = Navigator(state)

    @Test
    fun navigatePushesOntoTheCurrentTab() {
        navigator.navigate(Detail(1))

        assertEquals(listOf(TabA, Detail(1)), state.backStacks.getValue(TabA).toList())
        assertEquals(Detail(1), state.currentRoute)
    }

    @Test
    fun navigatingToATabSwitchesTabAndKeepsEachStack() {
        navigator.navigate(Detail(1))
        navigator.navigate(TabB)

        assertEquals(TabB, state.topLevelRoute)
        assertEquals(listOf(TabA, Detail(1)), state.backStacks.getValue(TabA).toList())
        assertEquals(listOf(TabA, TabB), state.stacksInUse)
    }

    @Test
    fun backFromAnotherTabRootReturnsToTheStartTab() {
        navigator.navigate(TabB)
        navigator.goBack()

        assertEquals(TabA, state.topLevelRoute)
    }

    @Test
    fun popUpToCurrentReplacesTheTopScreen() {
        navigator.navigate(Detail(1))
        navigator.navigate(Detail(2), popUpTo = PopUpTo.Current)

        assertEquals(listOf(TabA, Detail(2)), state.backStacks.getValue(TabA).toList())
    }

    @Test
    fun reselectingTheCurrentTabPopsItToItsRoot() {
        navigator.navigate(Detail(1))
        navigator.navigate(Detail(2))
        navigator.selectTopLevel(TabA)

        assertEquals(listOf(TabA), state.backStacks.getValue(TabA).toList())
    }

    @Test
    fun aRouteIsNeverOnTheSameStackTwice() {
        navigator.navigate(Detail(1))
        navigator.navigate(Detail(2))
        navigator.navigate(Detail(1))

        assertEquals(listOf(TabA, Detail(2), Detail(1)), state.backStacks.getValue(TabA).toList())
    }
}

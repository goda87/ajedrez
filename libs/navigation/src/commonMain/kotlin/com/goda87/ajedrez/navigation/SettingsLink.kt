package com.goda87.ajedrez.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import org.jetbrains.compose.resources.StringResource

/**
 * An entry of the settings screen that opens another feature's screen (players, credits…), so the settings
 * feature does not import that feature's route. Contribute it with `@Provides @IntoSet`; sorted by [order].
 */
public data class SettingsLink(
    val route: NavKey,
    val label: StringResource,
    val icon: ImageVector,
    val order: Int,
    /** Shown only while the device is not "solo offline" (ADR-0008), like online tabs. */
    val requiresOnline: Boolean = false,
)

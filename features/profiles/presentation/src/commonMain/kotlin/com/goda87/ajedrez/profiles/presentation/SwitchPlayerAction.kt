package com.goda87.ajedrez.profiles.presentation

import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.goda87.ajedrez.navigation.TopBarAction
import com.goda87.ajedrez.profiles.domain.AskWhoPlaysUseCase
import com.goda87.ajedrez.profiles.domain.ObserveActiveProfileUseCase
import com.goda87.ajedrez.profiles.domain.ObserveProfilesUseCase
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.presentation.resources.Res
import com.goda87.ajedrez.profiles.presentation.resources.profiles_switch_from
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import org.jetbrains.compose.resources.stringResource

/**
 * The active player's avatar in the top bar of "Jugar": one tap brings back "¿Quién juega?". Hidden with a single
 * profile, where there is nobody to switch to.
 */
@Inject
@ContributesIntoSet(AppScope::class)
internal class SwitchPlayerAction(
    private val observeProfiles: ObserveProfilesUseCase,
    private val observeActive: ObserveActiveProfileUseCase,
    private val askWhoPlays: AskWhoPlaysUseCase,
) : TopBarAction {
    override val order: Int = 0

    @Composable
    override fun Content() {
        val profiles by observeProfiles().collectAsState()
        // A new flow on every recomposition would restart the collection each time.
        val activeFlow = remember { observeActive() }
        val active by activeFlow.collectAsState(initial = null)
        SwitchPlayerButton(active.takeIf { profiles.size > 1 }, onClick = { askWhoPlays() })
    }
}

@Composable
internal fun SwitchPlayerButton(active: PlayerProfile?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (active == null) return
    val description = stringResource(Res.string.profiles_switch_from, active.nickname)
    IconButton(
        onClick = onClick,
        modifier = modifier.testTag("switch_player_action").semantics { contentDescription = description },
    ) {
        ProfileAvatarImage(active.avatar, active.color, size = 36.dp)
    }
}

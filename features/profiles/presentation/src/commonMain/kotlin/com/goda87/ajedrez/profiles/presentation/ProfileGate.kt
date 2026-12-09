package com.goda87.ajedrez.profiles.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.AppGate
import com.goda87.ajedrez.profiles.domain.PlayerProfile
import com.goda87.ajedrez.profiles.domain.ProfileAvatar
import com.goda87.ajedrez.profiles.domain.ProfileColor
import com.goda87.ajedrez.profiles.domain.ProfileDraft
import com.goda87.ajedrez.profiles.domain.ProfileId
import com.goda87.ajedrez.profiles.domain.ProfileKind
import com.goda87.ajedrez.profiles.presentation.resources.Res
import com.goda87.ajedrez.profiles.presentation.resources.profiles_start
import com.goda87.ajedrez.profiles.presentation.resources.profiles_welcome_body
import com.goda87.ajedrez.profiles.presentation.resources.profiles_welcome_title
import com.goda87.ajedrez.profiles.presentation.resources.profiles_who_plays
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.metroViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * Nothing is shown until someone is playing: the first run creates a profile, and with several profiles the app
 * asks who is playing. The app leaves composition meanwhile, so after a switch it starts again on its first tab.
 */
@Inject
@ContributesIntoSet(AppScope::class)
internal class ProfileGate : AppGate {
    override val order: Int = 0

    @Composable
    override fun Content(content: @Composable () -> Unit) {
        val viewModel: ProfileGateViewModel = metroViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        when (val gate = state) {
            ProfileGateUiState.Ready -> content()
            is ProfileGateUiState.Welcome -> WelcomeScreen(gate.form, viewModel::onFormChange, viewModel::onCreate)
            is ProfileGateUiState.WhoPlays -> WhoPlaysScreen(gate.profiles, viewModel::onChoose)
        }
    }
}

@Composable
internal fun WelcomeScreen(
    form: ProfileFormUi,
    onChange: (ProfileDraft) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(AppTheme.spacing.m),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        ) {
            Column(
                Modifier.widthIn(max = ContentMaxWidth),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
            ) {
                Text(
                    text = stringResource(Res.string.profiles_welcome_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(Res.string.profiles_welcome_body), style = MaterialTheme.typography.bodyMedium)
                ProfileForm(form, onChange)
                Button(onClick = onCreate, modifier = Modifier.fillMaxWidth().testTag("create_profile")) {
                    Text(stringResource(Res.string.profiles_start))
                }
            }
        }
    }
}

@Composable
internal fun WhoPlaysScreen(
    profiles: List<PlayerProfile>,
    onChoose: (ProfileId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(top = AppTheme.spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(Res.string.profiles_who_plays), style = MaterialTheme.typography.headlineMedium)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 140.dp),
                contentPadding = PaddingValues(AppTheme.spacing.l),
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
                modifier = Modifier.widthIn(max = ContentMaxWidth),
            ) {
                items(profiles, key = { it.id.value }) { profile ->
                    Column(
                        modifier = Modifier
                            .clickable(role = Role.Button) { onChoose(profile.id) }
                            .padding(AppTheme.spacing.s)
                            .testTag("who_${profile.id.value}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
                    ) {
                        ProfileAvatarImage(profile.avatar, profile.color, size = 96.dp)
                        Text(
                            text = profile.nickname,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Forms and grids stop growing on tablets and desktop windows. */
private val ContentMaxWidth = 560.dp

@Preview
@Composable
private fun WelcomeScreenPreview() {
    AppTheme { WelcomeScreen(ProfileFormUi(ProfileDraft("Ana")), onChange = {}, onCreate = {}) }
}

@Preview
@Composable
private fun WhoPlaysScreenPreview() {
    AppTheme {
        WhoPlaysScreen(
            profiles = listOf(
                PlayerProfile(ProfileId("a"), "Ana", ProfileAvatar.QUEEN, ProfileColor.PURPLE, ProfileKind.CHILD),
                PlayerProfile(ProfileId("b"), "Leo", ProfileAvatar.KNIGHT, ProfileColor.GREEN, ProfileKind.CHILD),
                PlayerProfile(ProfileId("c"), "Papá", ProfileAvatar.KING, ProfileColor.BLUE, ProfileKind.ADULT),
            ),
            onChoose = {},
        )
    }
}

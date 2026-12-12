package com.goda87.ajedrez.account.presentation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.account.presentation.resources.Res
import com.goda87.ajedrez.account.presentation.resources.account_settings_link
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.navigation.SettingsLink
import com.goda87.ajedrez.navigation.SubgraphContributor
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

@Serializable
public data object AccountRoute : NavKey

@Serializable
public data object RedeemInviteRoute : NavKey

@Serializable
public data object LinkDeviceRoute : NavKey

@Inject
@ContributesIntoSet(AppScope::class)
internal class AccountSubgraph : SubgraphContributor {
    context(scope: EntryProviderScope<NavKey>)
    override fun contribute(navigator: Navigator) {
        scope.accountEntry(navigator)
        scope.redeemEntry(navigator)
        scope.linkDeviceEntry(navigator)
    }

    override val routeSerializers: SerializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(AccountRoute::class)
            subclass(RedeemInviteRoute::class)
            subclass(LinkDeviceRoute::class)
        }
    }
}

@ContributesTo(AppScope::class)
@BindingContainer
public object AccountSettingsModule {
    @Provides
    @IntoSet
    internal fun provideAccountLink(): SettingsLink = SettingsLink(
        route = AccountRoute,
        label = Res.string.account_settings_link,
        icon = Icons.Filled.AccountCircle,
        order = 50,
        requiresOnline = true,
    )
}

private fun EntryProviderScope<NavKey>.accountEntry(navigator: Navigator) = entry<AccountRoute> {
    val viewModel: AccountViewModel = metroViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    OnScreen(viewModel::onShown, viewModel::onHidden)
    LaunchedEffect(viewModel) { viewModel.effects.collect { navigator.goBack() } }
    AccountScreen(state = state, onBack = navigator::goBack, actions = accountActions(viewModel, navigator))
}

private fun accountActions(viewModel: AccountViewModel, navigator: Navigator): AccountActions {
    val act = viewModel::onAction
    return AccountActions(
        onRedeem = { navigator.navigate(RedeemInviteRoute) },
        onLinkDevice = { navigator.navigate(LinkDeviceRoute) },
        onLink = { local, child -> act(AccountAction.Link(local, child)) },
        onAddChild = { act(AccountAction.AddChild(it)) },
        onRename = { child, nickname -> act(AccountAction.Rename(child, nickname)) },
        onChangeAvatar = { child, avatar -> act(AccountAction.ChangeAvatar(child, avatar)) },
        onClubChange = { child, club, member -> act(AccountAction.ClubChange(child, club, member)) },
        onEraseChild = { act(AccountAction.EraseChild(it)) },
        onCreateLinkCode = { act(AccountAction.CreateLinkCode(it)) },
        onDismissLinkCode = { act(AccountAction.DismissLinkCode) },
        onRevokeDevice = { act(AccountAction.RevokeDevice(it)) },
        onSignOut = { act(AccountAction.SignOut) },
        onEraseFamily = { act(AccountAction.EraseFamily) },
        onDismissProblem = { act(AccountAction.DismissProblem) },
    )
}

private fun EntryProviderScope<NavKey>.redeemEntry(navigator: Navigator) = entry<RedeemInviteRoute> {
    val viewModel: RedeemViewModel = metroViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    OnScreen(viewModel::onShown, viewModel::onHidden)
    LaunchedEffect(viewModel) { viewModel.done.collect { navigator.goBack() } }
    RedeemScreen(
        state = state,
        onBack = navigator::goBack,
        actions = RedeemActions(
            onCodeChange = viewModel::onCodeChange,
            onPlayerToggle = viewModel::onPlayerToggle,
            onExistingToggle = viewModel::onExistingToggle,
            onTermsChange = viewModel::onTermsChange,
            onSubmit = viewModel::onSubmit,
            onDismissProblem = viewModel::onDismissProblem,
        ),
    )
}

private fun EntryProviderScope<NavKey>.linkDeviceEntry(navigator: Navigator) = entry<LinkDeviceRoute> {
    val viewModel: LinkDeviceViewModel = metroViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    OnScreen(viewModel::onShown, viewModel::onHidden)
    LaunchedEffect(viewModel) { viewModel.done.collect { navigator.goBack() } }
    LinkDeviceScreen(
        state = state,
        onCodeChange = viewModel::onCodeChange,
        onSubmit = viewModel::onSubmit,
        onBack = navigator::goBack,
        onDismissProblem = viewModel::onDismissProblem,
    )
}

/** Tells the account lock while this screen is on screen (see [AccountLock]). */
@Composable
private fun OnScreen(shown: () -> Unit, hidden: () -> Unit) {
    DisposableEffect(Unit) {
        shown()
        onDispose(hidden)
    }
}

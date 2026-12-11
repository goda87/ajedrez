package com.goda87.ajedrez.credits.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.goda87.ajedrez.credits.presentation.resources.Res
import com.goda87.ajedrez.credits.presentation.resources.credits_app_license
import com.goda87.ajedrez.credits.presentation.resources.credits_free_software
import com.goda87.ajedrez.credits.presentation.resources.credits_license_of
import com.goda87.ajedrez.credits.presentation.resources.credits_or_later
import com.goda87.ajedrez.credits.presentation.resources.credits_source_code
import com.goda87.ajedrez.credits.presentation.resources.credits_third_party
import com.goda87.ajedrez.credits.presentation.resources.credits_title
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.Navigator
import com.goda87.ajedrez.parental.ParentalGate
import com.goda87.ajedrez.parental.rememberExternalLinkOpener
import org.jetbrains.compose.resources.stringResource

internal fun EntryProviderScope<NavKey>.creditsScreens(navigator: Navigator, gate: ParentalGate) {
    entry<CreditsRoute> {
        val openLink = rememberExternalLinkOpener(gate)
        CreditsScreen(
            onBack = navigator::goBack,
            onLicenseClick = { navigator.navigate(LicenseTextRoute(it)) },
            onSourceClick = { openLink(AppSource.URL) },
        )
    }
    entry<LicenseTextRoute> { route ->
        LicenseTextScreen(license = route.license, onBack = navigator::goBack)
    }
}

/** Static content, so no ViewModel. The source-code link asks for the adult's PIN first (ADR-0008). */
@Composable
internal fun CreditsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onLicenseClick: (License) -> Unit = {},
    onSourceClick: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = stringResource(Res.string.credits_title), onBack = onBack) },
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                Text(
                    text = stringResource(Res.string.credits_free_software),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(AppTheme.spacing.m),
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable(onClick = onSourceClick).testTag("source_code"),
                    headlineContent = { Text(stringResource(Res.string.credits_source_code)) },
                    supportingContent = { Text(AppSource.URL) },
                )
            }
            item {
                ListItem(
                    modifier = Modifier
                        .clickable { onLicenseClick(License.GPL_3_0) }
                        .testTag("app_license"),
                    headlineContent = { Text(stringResource(Res.string.credits_app_license)) },
                    supportingContent = { Text(licenseLabel(License.GPL_3_0.title, orLater = true)) },
                )
            }
            item { HorizontalDivider() }
            item { SectionHeader(stringResource(Res.string.credits_third_party)) }
            items(credits, key = { it.name }) { credit ->
                ListItem(
                    modifier = Modifier
                        .clickable { onLicenseClick(credit.license) }
                        .testTag("credit_${credit.name}"),
                    headlineContent = { Text(credit.name) },
                    supportingContent = {
                        Text(
                            stringResource(credit.use) + "\n" + credit.authors + " · " +
                                stringResource(
                                    Res.string.credits_license_of,
                                    licenseLabel(credit.licenseName, credit.orLater),
                                ),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun licenseLabel(name: String, orLater: Boolean): String =
    if (orLater) stringResource(Res.string.credits_or_later, name) else name

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(PaddingValues(horizontal = AppTheme.spacing.m, vertical = AppTheme.spacing.s)),
    )
}

@Preview
@Composable
private fun CreditsScreenPreview() {
    AppTheme { CreditsScreen() }
}

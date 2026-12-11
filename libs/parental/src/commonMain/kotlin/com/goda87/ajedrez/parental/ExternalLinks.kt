package com.goda87.ajedrez.parental

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalUriHandler
import kotlinx.coroutines.launch

/**
 * Opens [url] with [open] only once an adult has entered the PIN (ADR-0008, and the App Store's Kids category).
 * Returns whether it was opened.
 */
public suspend fun ParentalGate.openExternalLink(url: String, open: (String) -> Unit): Boolean =
    requestUnlock(UnlockReason.EXTERNAL_LINK).also { unlocked -> if (unlocked) open(url) }

/** The only way a screen opens a link outside the app: asks for the adult's PIN, then opens the browser. */
@Composable
public fun rememberExternalLinkOpener(gate: ParentalGate): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    return remember(gate, uriHandler, scope) {
        { url -> scope.launch { gate.openExternalLink(url, uriHandler::openUri) } }
    }
}

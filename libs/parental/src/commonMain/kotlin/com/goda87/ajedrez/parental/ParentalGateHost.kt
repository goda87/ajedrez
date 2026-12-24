package com.goda87.ajedrez.parental

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.goda87.ajedrez.designsystem.theme.AppTheme
import com.goda87.ajedrez.navigation.AppGate
import com.goda87.ajedrez.parental.resources.Res
import com.goda87.ajedrez.parental.resources.parental_cancel
import com.goda87.ajedrez.parental.resources.parental_challenge
import com.goda87.ajedrez.parental.resources.parental_challenge_answer
import com.goda87.ajedrez.parental.resources.parental_create
import com.goda87.ajedrez.parental.resources.parental_error_challenge
import com.goda87.ajedrez.parental.resources.parental_error_locked
import com.goda87.ajedrez.parental.resources.parental_error_mismatch
import com.goda87.ajedrez.parental.resources.parental_error_short
import com.goda87.ajedrez.parental.resources.parental_error_wrong
import com.goda87.ajedrez.parental.resources.parental_forgot
import com.goda87.ajedrez.parental.resources.parental_keep
import com.goda87.ajedrez.parental.resources.parental_ok
import com.goda87.ajedrez.parental.resources.parental_pin
import com.goda87.ajedrez.parental.resources.parental_pin_again
import com.goda87.ajedrez.parental.resources.parental_reason_account
import com.goda87.ajedrez.parental.resources.parental_reason_change
import com.goda87.ajedrez.parental.resources.parental_reason_delete_profile
import com.goda87.ajedrez.parental.resources.parental_reason_link
import com.goda87.ajedrez.parental.resources.parental_reason_online
import com.goda87.ajedrez.parental.resources.parental_reset
import com.goda87.ajedrez.parental.resources.parental_reset_question
import com.goda87.ajedrez.parental.resources.parental_title_change
import com.goda87.ajedrez.parental.resources.parental_title_link
import com.goda87.ajedrez.parental.resources.parental_title_online
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Draws the PIN dialog over the whole app whenever [ParentalGateController] asks for it, so any screen can call
 * [ParentalGate.requestUnlock]. The outermost gate: it wraps even "¿Quién juega?".
 */
@Inject
@ContributesIntoSet(AppScope::class)
internal class ParentalGateHost(private val controller: ParentalGateController) : AppGate {
    override val order: Int = -100

    @Composable
    override fun Content(content: @Composable () -> Unit) {
        content()
        val request by controller.request.collectAsState()
        val scope = rememberCoroutineScope()
        request?.let { current ->
            PinDialog(
                request = current,
                actions = PinDialogActions(
                    onSubmit = { entry, again, challenge ->
                        scope.launch { controller.submit(entry, again, challenge) }
                    },
                    onCancel = controller::cancel,
                    onForgot = controller::forgot,
                    onKeepPin = controller::keepPin,
                    onReset = { scope.launch { controller.confirmReset() } },
                ),
            )
        }
    }
}

internal data class PinDialogActions(
    val onSubmit: (entry: String, again: String, challenge: String) -> Unit = { _, _, _ -> },
    val onCancel: () -> Unit = {},
    val onForgot: () -> Unit = {},
    val onKeepPin: () -> Unit = {},
    val onReset: () -> Unit = {},
)

/** Stateless: what [request] says, two fields when creating, and "He olvidado el PIN" when verifying. */
@Composable
internal fun PinDialog(request: PinRequest, actions: PinDialogActions) {
    if (request.confirmingReset) {
        AlertDialog(
            onDismissRequest = actions.onKeepPin,
            text = { Text(stringResource(Res.string.parental_reset_question)) },
            confirmButton = {
                TextButton(onClick = actions.onReset, modifier = Modifier.testTag("parental_reset")) {
                    Text(stringResource(Res.string.parental_reset))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onKeepPin) { Text(stringResource(Res.string.parental_keep)) }
            },
        )
        return
    }
    var entry by remember(request.mode) { mutableStateOf("") }
    var again by remember(request.mode) { mutableStateOf("") }
    // A new challenge clears the old answer.
    var solved by remember(request.mode, request.challenge) { mutableStateOf("") }
    val creating = request.mode == PinMode.CREATE
    AlertDialog(
        onDismissRequest = actions.onCancel,
        title = { Text(stringResource(request.reason.title)) },
        text = {
            // Scrolls: with the challenge, two PIN fields and an error, a phone's keyboard would hide the last ones.
            Column(
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(stringResource(if (creating) Res.string.parental_create else request.reason.explanation))
                request.challenge?.let { challenge ->
                    Text(stringResource(Res.string.parental_challenge, challenge.left, challenge.right))
                    OutlinedTextField(
                        value = solved,
                        onValueChange = { solved = it },
                        label = { Text(stringResource(Res.string.parental_challenge_answer)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("parental_challenge"),
                    )
                }
                PinField(entry, { entry = it }, stringResource(Res.string.parental_pin), "parental_pin")
                if (creating) {
                    PinField(again, { again = it }, stringResource(Res.string.parental_pin_again), "parental_pin_again")
                }
                request.error?.let {
                    Text(
                        errorText(it),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("parental_error"),
                    )
                }
                if (!creating) {
                    TextButton(onClick = actions.onForgot, modifier = Modifier.testTag("parental_forgot")) {
                        Text(stringResource(Res.string.parental_forgot))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { actions.onSubmit(entry, if (creating) again else entry, solved) },
                modifier = Modifier.testTag("parental_ok"),
            ) { Text(stringResource(Res.string.parental_ok)) }
        },
        dismissButton = {
            TextButton(onClick = actions.onCancel, modifier = Modifier.testTag("parental_cancel")) {
                Text(stringResource(Res.string.parental_cancel))
            }
        },
    )
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String, tag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        // "PIN o contraseña": a digits-only keyboard would leave no way to type a password with letters.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun errorText(error: PinError): String = when (error) {
    is PinError.Wrong -> stringResource(Res.string.parental_error_wrong, error.triesLeft)
    is PinError.Locked -> stringResource(Res.string.parental_error_locked, waitText(error))
    PinError.TooShort -> stringResource(Res.string.parental_error_short)
    PinError.Mismatch -> stringResource(Res.string.parental_error_mismatch)
    PinError.WrongChallenge -> stringResource(Res.string.parental_error_challenge)
}

/** "30 s", "2 min", "1 h": the wait left, rounded up. */
private fun waitText(error: PinError.Locked): String {
    val left = error.until - Clock.System.now()
    val roundedUp = left + 1.minutes - 1.milliseconds
    return when {
        left >= 1.hours -> "${(left + 1.hours - 1.milliseconds).inWholeHours} h"
        left >= 1.minutes -> "${roundedUp.inWholeMinutes} min"
        else -> "${left.inWholeSeconds.coerceAtLeast(1)} s"
    }
}

private val UnlockReason.title
    get() = when (this) {
        UnlockReason.ONLINE_SETTING -> Res.string.parental_title_online
        UnlockReason.CHANGE_PIN -> Res.string.parental_title_change
        UnlockReason.EXTERNAL_LINK -> Res.string.parental_title_link
        UnlockReason.ONLINE_ACCOUNT -> Res.string.parental_title_online
        UnlockReason.DELETE_PROFILE -> Res.string.parental_title_online
    }

private val UnlockReason.explanation
    get() = when (this) {
        UnlockReason.ONLINE_SETTING -> Res.string.parental_reason_online
        UnlockReason.CHANGE_PIN -> Res.string.parental_reason_change
        UnlockReason.EXTERNAL_LINK -> Res.string.parental_reason_link
        UnlockReason.ONLINE_ACCOUNT -> Res.string.parental_reason_account
        UnlockReason.DELETE_PROFILE -> Res.string.parental_reason_delete_profile
    }

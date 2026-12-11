package com.goda87.ajedrez.apiclient

import com.goda87.ajedrez.parental.OnlineAccessGate
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The device is "solo offline" (ADR-0008): nothing may reach the backend until an adult opens the gate. */
public class OnlineDisabledException : IllegalStateException("Online access is closed on this device")

/**
 * Refuses every request while [gate] is closed, before it reaches the engine: the protection does not depend on
 * screens hiding buttons.
 */
internal fun onlineGatePlugin(gate: OnlineAccessGate) = createClientPlugin("OnlineGate") {
    onRequest { _, _ -> if (!gate.isOpen.value) throw OnlineDisabledException() }
}

/**
 * The backend client. Online features use its [http] and never build their own `HttpClient` (ADR-0008); requests
 * fail with [OnlineDisabledException] while the device is offline-only.
 */
@Inject
@SingleIn(AppScope::class)
public class ApiClient(client: HttpClient, private val gate: OnlineAccessGate) {
    public val http: HttpClient = client.config { install(onlineGatePlugin(gate)) }

    /**
     * Runs [block] while the gate stays open and cancels it the moment an adult closes it (or resets the PIN),
     * failing with [OnlineDisabledException]. Long-lived connections — the events WebSocket — live in here, so
     * closing the gate also closes them: the request check alone only stops new ones.
     */
    public suspend fun <T> whileOnline(block: suspend CoroutineScope.() -> T): T {
        if (!gate.isOpen.value) throw OnlineDisabledException()
        return coroutineScope {
            val watcher = launch {
                gate.isOpen.first { !it }
                throw OnlineDisabledException()
            }
            try {
                block()
            } finally {
                watcher.cancel()
            }
        }
    }
}

package eu.siacs.conversations.m3.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import eu.siacs.conversations.services.XmppConnectionService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Glue between the (Java) [XmppConnectionService] and the Compose UI.
 *
 * The service notifies the hosting activity through its listener interfaces; every notification
 * bumps [revision], which makes the Compose screens re-read the state they display.
 */
class XmppBridge {
    private val _service = MutableStateFlow<XmppConnectionService?>(null)
    val service: StateFlow<XmppConnectionService?> = _service.asStateFlow()

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private val _messages = MutableStateFlow<UiMessage?>(null)
    val messages: StateFlow<UiMessage?> = _messages.asStateFlow()

    fun attach(service: XmppConnectionService) {
        _service.value = service
        invalidate()
    }

    fun detach() {
        _service.value = null
    }

    fun invalidate() {
        _revision.update { it + 1 }
    }

    fun toast(text: String) {
        _messages.value = UiMessage(text)
    }

    fun consumeMessage() {
        _messages.value = null
    }
}

/** A one-off message for a snackbar. */
data class UiMessage(val text: String, val id: Long = System.nanoTime())

val LocalXmppBridge = staticCompositionLocalOf { XmppBridge() }

@Composable
fun rememberService(): State<XmppConnectionService?> = LocalXmppBridge.current.service.collectAsState()

@Composable
fun rememberRevision(): State<Long> = LocalXmppBridge.current.revision.collectAsState()

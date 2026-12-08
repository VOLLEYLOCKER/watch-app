package app.car.control.wear

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

object StatusStore {
    var status by mutableStateOf("Статусу ще немає")
    var ack by mutableStateOf("")
}

class ListenerService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        val text = String(event.data)
        when (event.path) {
            "/status" -> StatusStore.status = text
            "/ack" -> StatusStore.ack = text
        }
    }
}

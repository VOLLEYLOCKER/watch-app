package app.car.control.wear

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService

object StatusStore {
    var cards by mutableStateOf<Map<String, String>>(emptyMap())
    var ack by mutableStateOf("")

    fun apply(map: DataMap) {
        cards = listOf("status", "balance", "last").associateWith { map.getString(it, "") }
    }

    /** Read the latest cards the phone has published (works after a cold start). */
    fun load(ctx: Context) {
        Wearable.getDataClient(ctx).dataItems.addOnSuccessListener { buf ->
            buf.forEach { item ->
                if (item.uri.path == "/cards") apply(DataMapItem.fromDataItem(item).dataMap)
            }
            buf.release()
        }
    }
}

class ListenerService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == "/ack") StatusStore.ack = String(event.data)
    }

    override fun onDataChanged(events: DataEventBuffer) {
        events.forEach { e ->
            if (e.type == DataEvent.TYPE_CHANGED && e.dataItem.uri.path == "/cards") {
                StatusStore.apply(DataMapItem.fromDataItem(e.dataItem).dataMap)
            }
        }
    }
}

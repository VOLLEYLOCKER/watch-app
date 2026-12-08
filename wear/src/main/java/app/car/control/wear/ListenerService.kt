package app.car.control.wear

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService

object StatusStore {
    private val KEYS = listOf("status", "balance", "last")

    var cards by mutableStateOf<Map<String, String>>(emptyMap())
    var ack by mutableStateOf("")

    private fun sp(c: Context) = c.getSharedPreferences("w", Context.MODE_PRIVATE)

    /** Cards persisted on the watch, so the tile and complication work after a cold start. */
    fun saved(c: Context): Map<String, String> =
        KEYS.associateWith { sp(c).getString("c_$it", "") ?: "" }

    fun restore(c: Context) {
        if (cards.isEmpty()) cards = saved(c)
    }

    fun apply(c: Context, map: DataMap) {
        val m = KEYS.associateWith { map.getString(it, "") }
        cards = m
        sp(c).edit().apply { m.forEach { (k, v) -> putString("c_$k", v) } }.apply()
        refreshSurfaces(c)
    }

    fun setAck(c: Context, text: String) {
        ack = text
        c.getSharedPreferences("tile", Context.MODE_PRIVATE).edit().putString("note", text).apply()
        TileService.getUpdater(c).requestUpdate(CarTile::class.java)
    }

    fun refreshSurfaces(c: Context) {
        TileService.getUpdater(c).requestUpdate(CarTile::class.java)
        ComplicationDataSourceUpdateRequester
            .create(c, ComponentName(c, CarComplication::class.java))
            .requestUpdateAll()
    }

    /** Read the latest cards the phone has published (works after a cold start). */
    fun load(ctx: Context) {
        restore(ctx)
        Wearable.getDataClient(ctx).dataItems.addOnSuccessListener { buf ->
            buf.forEach { item ->
                if (item.uri.path == "/cards") apply(ctx, DataMapItem.fromDataItem(item).dataMap)
            }
            buf.release()
        }
    }
}

class ListenerService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == "/ack") StatusStore.setAck(this, String(event.data))
    }

    override fun onDataChanged(events: DataEventBuffer) {
        events.forEach { e ->
            if (e.type == DataEvent.TYPE_CHANGED && e.dataItem.uri.path == "/cards") {
                StatusStore.apply(this, DataMapItem.fromDataItem(e.dataItem).dataMap)
            }
        }
    }
}

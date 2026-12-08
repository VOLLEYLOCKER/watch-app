package app.car.control.wear

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.FontStyle
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

private val RISKY = setOf("start", "unlock")

class CarTile : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val sp = getSharedPreferences("tile", Context.MODE_PRIVATE)
        val clicked = requestParams.currentState.lastClickableId
        if (clicked.isNotEmpty()) handleClick(sp, clicked)

        // a click is valid only for the layout that was rendered last: stale ids are ignored,
        // so a refresh can never resend an old command
        val nonce = System.currentTimeMillis().toString()
        sp.edit().putString("nonce", nonce).apply()

        val armed = sp.getString("armed", "").orEmpty()
        val armedFresh = armed.isNotEmpty() && System.currentTimeMillis() - sp.getLong("armedAt", 0) < 3000
        val cards = StatusStore.saved(this)
        val status = cards["status"].orEmpty()
        val head = if (status.isEmpty()) {
            "Статусу ще немає"
        } else {
            listOfNotNull(voltsOf(status)?.let { "$it В" }, timeOf(status)).joinToString(" · ")
                .ifEmpty { "Статус є" }
        }
        val note = sp.getString("note", "").orEmpty()

        fun b(key: String, label: String, color: Int) =
            button(key, if (armedFresh && armed == key) "Підтвердити?" else label, nonce,
                if (armedFresh && armed == key) 0xFFE65100.toInt() else color)

        val root = Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(text(head, 15f, 0xFFFFFFFF.toInt()))
            .addContent(text(note.ifEmpty { " " }, 11f, 0xFFAAAAAA.toInt(), maxLines = 1))
            .addContent(gap(6f))
            .addContent(
                Row.Builder()
                    .addContent(b("start", "Запуск", 0xFF2E7D32.toInt()))
                    .addContent(gapW(6f))
                    .addContent(b("stop", "Стоп", 0xFFC62828.toInt()))
                    .build(),
            )
            .addContent(gap(6f))
            .addContent(
                Row.Builder()
                    .addContent(b("lock", "Закрити", 0xFF37474F.toInt()))
                    .addContent(gapW(6f))
                    .addContent(b("unlock", "Відкрити", 0xFF37474F.toInt()))
                    .build(),
            )
            .build()

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion("1")
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root))
            .build()
        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())

    private fun handleClick(sp: android.content.SharedPreferences, id: String) {
        val parts = id.split("|")
        val key = parts.getOrElse(0) { "" }
        if (parts.getOrElse(1) { "" } != sp.getString("nonce", "")) return
        if (key !in setOf("start", "stop", "lock", "unlock")) return
        val now = System.currentTimeMillis()
        if (key in RISKY) {
            val ok = sp.getString("armed", "") == key && now - sp.getLong("armedAt", 0) < 3000
            if (!ok) {
                sp.edit().putString("armed", key).putLong("armedAt", now)
                    .putString("note", "Торкніться ще раз").apply()
                return
            }
        }
        sp.edit().remove("armed").putString("note", "Надсилаю…").apply()
        val ctx = applicationContext
        sendCmd(ctx, key) { res ->
            ctx.getSharedPreferences("tile", Context.MODE_PRIVATE).edit().putString("note", res).apply()
            getUpdater(ctx).requestUpdate(CarTile::class.java)
        }
    }

    private fun text(t: String, size: Float, color: Int, maxLines: Int = 2): LayoutElement =
        Text.Builder()
            .setText(t)
            .setMaxLines(maxLines)
            .setFontStyle(FontStyle.Builder().setSize(sp(size)).setColor(argb(color)).build())
            .build()

    private fun gap(h: Float): LayoutElement = Spacer.Builder().setHeight(dp(h)).build()
    private fun gapW(w: Float): LayoutElement = Spacer.Builder().setWidth(dp(w)).build()

    private fun button(key: String, label: String, nonce: String, color: Int): LayoutElement =
        Box.Builder()
            .setWidth(dp(72f))
            .setHeight(dp(46f))
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(color))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(16f)).build())
                            .build(),
                    )
                    .setClickable(
                        ModifiersBuilders.Clickable.Builder()
                            .setId("$key|$nonce")
                            .setOnClick(ActionBuilders.LoadAction.Builder().build())
                            .build(),
                    )
                    .build(),
            )
            .addContent(text(label, 13f, 0xFFFFFFFF.toInt(), maxLines = 1))
            .build()
}

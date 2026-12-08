package app.car.control.phone

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast

private const val ACT_CMD = "app.car.control.WIDGET_CMD"

class CarWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        fun refresh(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val ids = mgr.getAppWidgetIds(ComponentName(c, CarWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { mgr.updateAppWidget(it, build(c)) }
        }

        private fun build(c: Context): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_car)
            val status = c.getSharedPreferences("car", Context.MODE_PRIVATE).getString("card_status", "").orEmpty()
            val volts = Regex("Напряжение[^0-9]*([0-9]+[.,][0-9]+)").find(status)?.groupValues?.get(1)?.replace(',', '.')
            val time = status.lines().firstOrNull()?.trim()?.takeIf { it.length >= 5 }?.takeLast(5)
            val head = if (status.isEmpty()) "Статусу ще немає"
            else listOfNotNull(volts?.let { "$it В" }, time).joinToString(" · ").ifEmpty { "Статус є" }
            v.setTextViewText(R.id.w_status, head)

            // safe commands go straight out as SMS; risky ones open the app (biometrics + confirm)
            v.setOnClickPendingIntent(R.id.w_stop, cmd(c, "stop", 1))
            v.setOnClickPendingIntent(R.id.w_lock, cmd(c, "lock", 2))
            v.setOnClickPendingIntent(R.id.w_status_btn, cmd(c, "status", 3))
            v.setOnClickPendingIntent(R.id.w_panic, cmd(c, "panic", 4))
            v.setOnClickPendingIntent(R.id.w_start, open(c, "start", 5))
            v.setOnClickPendingIntent(R.id.w_unlock, open(c, "unlock", 6))
            return v
        }

        private fun cmd(c: Context, key: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                c, code,
                Intent(c, WidgetCmdReceiver::class.java).setAction(ACT_CMD).putExtra("key", key),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        private fun open(c: Context, key: String, code: Int): PendingIntent =
            PendingIntent.getActivity(
                c, code,
                Intent(c, MainActivity::class.java).putExtra("cmd", key)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
    }
}

/** Not exported: only the widget's own PendingIntents can reach it. */
class WidgetCmdReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACT_CMD) return
        val key = intent.getStringExtra("key").orEmpty()
        if (key !in setOf("stop", "lock", "status", "panic")) return
        Toast.makeText(context, Sms.send(context, key), Toast.LENGTH_SHORT).show()
    }
}

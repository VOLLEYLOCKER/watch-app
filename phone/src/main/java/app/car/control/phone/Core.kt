package app.car.control.phone

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.SmsManager
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Default SMS commands. 21, 20, 41 confirmed from the user's SMS history; the rest per StarLine manuals. */
val DEFAULT_CMDS = linkedMapOf(
    "lock" to "11",
    "unlock" to "10",
    "start" to "21",
    "stop" to "20",
    "status" to "41",
    "panic" to "19",
    "gps" to "40",
    "balance" to "45",
)

object Store {
    private fun sp(c: Context) = c.getSharedPreferences("car", Context.MODE_PRIVATE)
    fun number(c: Context): String = sp(c).getString("number", "") ?: ""
    fun setNumber(c: Context, v: String) = sp(c).edit().putString("number", v).apply()
    fun cmd(c: Context, key: String): String =
        sp(c).getString("cmd_$key", null) ?: DEFAULT_CMDS[key] ?: ""
    fun setCmd(c: Context, key: String, v: String) = sp(c).edit().putString("cmd_$key", v).apply()
    fun markCmd(c: Context, key: String) =
        sp(c).edit().putLong("last_cmd", System.currentTimeMillis()).putString("last_key", key).apply()
    fun lastKey(c: Context): String = sp(c).getString("last_key", "") ?: ""
    fun lastCmd(c: Context): Long = sp(c).getLong("last_cmd", 0L)
    fun bio(c: Context): Boolean = sp(c).getBoolean("bio", true)
    fun setBio(c: Context, v: Boolean) = sp(c).edit().putBoolean("bio", v).apply()
}

object Cards {
    val keys = listOf("status", "balance", "gps", "last")
    private val _flow = MutableStateFlow<Map<String, String>>(emptyMap())
    val flow: StateFlow<Map<String, String>> = _flow
    private val _loc = MutableStateFlow<String?>(null)
    val loc: StateFlow<String?> = _loc

    fun load(c: Context) {
        val sp = c.getSharedPreferences("car", Context.MODE_PRIVATE)
        _flow.value = keys.mapNotNull { k -> sp.getString("card_$k", null)?.let { k to it } }.toMap()
        _loc.value = sp.getString("loc", null)
    }

    /** Update one card (with its own timestamp) and mirror all cards to the watch. */
    fun set(c: Context, key: String, text: String) {
        val stamp = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date())
        val t = "$stamp\n$text"
        c.getSharedPreferences("car", Context.MODE_PRIVATE).edit().putString("card_$key", t).apply()
        _flow.value = _flow.value + (key to t)
        WearCards.push(c, _flow.value)
        CarWidget.refresh(c)
    }

    fun setLoc(c: Context, url: String) {
        c.getSharedPreferences("car", Context.MODE_PRIVATE).edit().putString("loc", url).apply()
        _loc.value = url
    }
}

object Summary {
    private val keys = listOf("Охрана", "Замки", "Двигатель", "Зажигание", "Топливо", "Напряжение", "Темп-ра в салоне")

    fun make(body: String): String {
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val picked = lines.filter { l -> keys.any { l.startsWith(it) } }
        val result = (if (picked.size >= 2) picked else lines.take(5)).joinToString("\n")
        val volts = Regex("Напряжение АКБ:\\s*([0-9]+[.,][0-9]+)").find(body)
            ?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()
        val warn = if (volts != null && volts < 12.2) "⚠ Низька напруга АКБ: $volts В\n" else ""
        return warn + result
    }

    /** Status/command replies (not alarms). */
    fun looksLikeStatus(body: String): Boolean =
        body.contains("Напряжение") || body.contains("Двигатель") ||
            body.contains("Охрана вкл") || body.contains("Охрана откл") ||
            body.contains("Охрана снята")

    /** Returns a map link if the SMS carries a link or two coordinates. */
    fun location(body: String): String? {
        Regex("https?://\\S+").find(body)?.let { return it.value }
        val nums = Regex("(-?\\d{1,3}[.,]\\d{3,})").findAll(body)
            .map { it.value.replace(',', '.').toDoubleOrNull() }.filterNotNull().toList()
        if (nums.size >= 2 && kotlin.math.abs(nums[0]) <= 90 && kotlin.math.abs(nums[1]) <= 180) {
            return "https://maps.google.com/?q=${nums[0]},${nums[1]}"
        }
        return null
    }
}

object Sms {
    fun send(c: Context, key: String): String {
        if (!DEFAULT_CMDS.containsKey(key)) return "Невідома команда"
        val number = Store.number(c)
        if (number.isBlank()) return "Вкажіть номер сигналізації"
        if (c.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return "Немає дозволу на SMS"
        }
        val text = Store.cmd(c, key)
        if (text.isBlank()) return "Порожня команда"
        return try {
            Store.markCmd(c, key)
            c.getSystemService(SmsManager::class.java).sendTextMessage(number, null, text, null, null)
            "Надіслано: $text"
        } catch (e: Exception) {
            "Помилка: ${e.message}"
        }
    }
}

object Wear {
    fun push(c: Context, path: String, text: String, done: (() -> Unit)? = null) {
        Wearable.getNodeClient(c).connectedNodes
            .addOnSuccessListener { nodes ->
                nodes.forEach { Wearable.getMessageClient(c).sendMessage(it.id, path, text.toByteArray()) }
                done?.invoke()
            }
            .addOnFailureListener { done?.invoke() }
    }
}

object WearCards {
    fun push(c: Context, cards: Map<String, String>) {
        val req = PutDataMapRequest.create("/cards")
        Cards.keys.forEach { req.dataMap.putString(it, cards[it] ?: "") }
        req.dataMap.putLong("t", System.currentTimeMillis())
        Wearable.getDataClient(c).putDataItem(req.asPutDataRequest().setUrgent())
    }
}

object Alert {
    /** Phone notification; Wear OS mirrors it to the watch automatically. */
    fun notify(c: Context, text: String) {
        if (c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("alarm", "Сигналізація", NotificationManager.IMPORTANCE_HIGH),
        )
        val pi = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(c, "alarm")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Сигналізація")
            .setContentText(text.lines().firstOrNull { it.isNotBlank() } ?: text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(1001, n)
    }
}

fun sameNumber(a: String, b: String): Boolean {
    val x = a.filter { it.isDigit() }.takeLast(9)
    val y = b.filter { it.isDigit() }.takeLast(9)
    return x.isNotEmpty() && x == y
}

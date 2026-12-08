package app.car.control.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Default SMS commands (confirmed from the user's own SMS history: 21, 20, 41; 10/11 per StarLine manuals). */
val DEFAULT_CMDS = linkedMapOf(
    "lock" to "11",
    "unlock" to "10",
    "start" to "21",
    "stop" to "20",
    "status" to "41",
)

object Store {
    private fun sp(c: Context) = c.getSharedPreferences("car", Context.MODE_PRIVATE)
    fun number(c: Context): String = sp(c).getString("number", "") ?: ""
    fun setNumber(c: Context, v: String) = sp(c).edit().putString("number", v).apply()
    fun cmd(c: Context, key: String): String =
        sp(c).getString("cmd_$key", null) ?: DEFAULT_CMDS[key] ?: ""
    fun setCmd(c: Context, key: String, v: String) = sp(c).edit().putString("cmd_$key", v).apply()
}

object Status {
    private val _flow = MutableStateFlow("Статусу ще немає")
    val flow: StateFlow<String> = _flow
    fun load(c: Context) {
        c.getSharedPreferences("car", Context.MODE_PRIVATE).getString("status", null)?.let { _flow.value = it }
    }
    fun set(c: Context, text: String) {
        val t = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) + "\n" + text
        c.getSharedPreferences("car", Context.MODE_PRIVATE).edit().putString("status", t).apply()
        _flow.value = t
    }
}

object Summary {
    private val keys = listOf("Охрана", "Замки", "Двигатель", "Зажигание", "Топливо", "Напряжение", "Темп-ра в салоне")
    fun make(body: String): String {
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val picked = lines.filter { l -> keys.any { l.startsWith(it) } }
        return (if (picked.size >= 2) picked else lines.take(5)).joinToString("\n")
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

fun sameNumber(a: String, b: String): Boolean {
    val x = a.filter { it.isDigit() }.takeLast(9)
    val y = b.filter { it.isDigit() }.takeLast(9)
    return x.isNotEmpty() && x == y
}

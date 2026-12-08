package app.car.control.phone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(i)
        if (msgs.isNullOrEmpty()) return
        val from = msgs.first().originatingAddress ?: return
        if (!sameNumber(from, Store.number(c))) return
        val body = msgs.joinToString("") { it.messageBody ?: "" }

        val recent = System.currentTimeMillis() - Store.lastCmd(c) < 120_000
        val key = Store.lastKey(c)
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }

        when {
            recent && key == "balance" -> Cards.set(c, "balance", lines.take(6).joinToString("\n"))
            recent && key == "gps" -> {
                Summary.location(body)?.let { Cards.setLoc(c, it) }
                Cards.set(c, "gps", lines.take(4).joinToString("\n"))
            }
            recent && key == "status" -> Cards.set(c, "status", Summary.make(body))
            recent -> Cards.set(c, "last", Summary.make(body))
            body.contains("Напряжение") -> Cards.set(c, "status", Summary.make(body))
            Summary.looksLikeStatus(body) -> Cards.set(c, "last", Summary.make(body))
            else -> {
                // the alarm wrote on its own: treat as an alert
                Cards.set(c, "last", "⚠ " + Summary.make(body))
                Alert.notify(c, body)
            }
        }
    }
}

class CommandService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != "/cmd") return
        val result = Sms.send(this, String(event.data))
        Wear.push(this, "/ack", result)
    }
}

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

        val loc = Summary.location(body)
        if (loc != null) Status.setLoc(c, loc)

        val recent = System.currentTimeMillis() - Store.lastCmd(c) < 120_000
        val isReply = recent || Summary.looksLikeStatus(body) || loc != null
        val summary = Summary.make(body)

        val shown = if (isReply) summary else "⚠ $summary"
        Status.set(c, shown)
        if (!isReply) Alert.notify(c, body)

        val pending = goAsync()
        Wear.push(c, "/status", shown) { pending.finish() }
    }
}

class CommandService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != "/cmd") return
        val result = Sms.send(this, String(event.data))
        Wear.push(this, "/ack", result)
    }
}

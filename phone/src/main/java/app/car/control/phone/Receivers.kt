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
        val summary = Summary.make(body)
        Status.set(c, summary)
        val pending = goAsync()
        Wear.push(c, "/status", summary) { pending.finish() }
    }
}

class CommandService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != "/cmd") return
        val result = Sms.send(this, String(event.data))
        Wear.push(this, "/ack", result)
    }
}

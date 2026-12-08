package app.car.control.wear

import android.content.Context
import com.google.android.gms.wearable.Wearable

/** Send a command key to the phone, which turns it into an SMS. */
fun sendCmd(ctx: Context, key: String, onResult: (String) -> Unit) {
    Wearable.getNodeClient(ctx).connectedNodes
        .addOnSuccessListener { nodes ->
            val node = nodes.firstOrNull()
            if (node == null) {
                onResult("Телефон не підключено")
            } else {
                Wearable.getMessageClient(ctx).sendMessage(node.id, "/cmd", key.toByteArray())
                    .addOnSuccessListener { onResult("Передано на телефон") }
                    .addOnFailureListener { onResult("Помилка передачі") }
            }
        }
        .addOnFailureListener { onResult("Помилка зв'язку") }
}

/** "12.6" from the status card, if present. */
fun voltsOf(card: String): String? =
    Regex("Напряжение[^0-9]*([0-9]+[.,][0-9]+)").find(card)?.groupValues?.get(1)?.replace(',', '.')

/** "HH:mm" from the card's first line (dd.MM HH:mm). */
fun timeOf(card: String): String? =
    card.lines().firstOrNull()?.trim()?.takeIf { it.length >= 5 }?.takeLast(5)

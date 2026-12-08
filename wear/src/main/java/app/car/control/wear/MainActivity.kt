package app.car.control.wear

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.delay

private data class Act(val key: String, val label: String, val risky: Boolean)

private val ACTS = listOf(
    Act("start", "Запустити двигун", true),
    Act("stop", "Заглушити", false),
    Act("lock", "Закрити", false),
    Act("unlock", "Відкрити", true),
    Act("panic", "Знайти авто", false),
    Act("status", "Статус", false),
)

private fun sendCmd(ctx: Context, key: String, onResult: (String) -> Unit) {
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Screen()
            }
        }
    }
}

@Composable
private fun Screen() {
    val ctx = LocalContext.current
    var armed by remember { mutableStateOf<String?>(null) }
    var local by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { StatusStore.load(ctx) }

    // second tap needed within 3 seconds for risky actions
    LaunchedEffect(armed) {
        if (armed != null) {
            delay(3000)
            armed = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        listOf("status" to "Статус", "balance" to "Баланс", "last" to "Остання відповідь").forEach { (k, title) ->
            val t = StatusStore.cards[k].orEmpty()
            if (t.isNotEmpty()) {
                Text(title, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text(t, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        if (StatusStore.cards.values.all { it.isEmpty() }) {
            Text("Статусу ще немає", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        val note = if (local.isNotEmpty()) local else StatusStore.ack
        if (note.isNotEmpty()) {
            Text(note, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(4.dp))
        ACTS.forEach { a ->
            Button(
                onClick = {
                    if (a.risky && armed != a.key) {
                        armed = a.key
                        local = "Натисніть ще раз"
                    } else {
                        armed = null
                        local = ""
                        sendCmd(ctx, a.key) { local = it }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (armed == a.key) "Підтвердити?" else a.label)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

package app.car.control.phone

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

private data class Action(val key: String, val label: String, val risky: Boolean)

private val ACTIONS = listOf(
    Action("start", "Запустити двигун", true),
    Action("stop", "Заглушити", false),
    Action("lock", "Закрити", false),
    Action("unlock", "Відкрити", true),
    Action("panic", "Знайти авто (сирена)", false),
    Action("gps", "Де авто (карта)", false),
)

private val CARD_TITLES = listOf(
    "status" to "Статус авто",
    "balance" to "Баланс SIM",
    "gps" to "Позиція",
    "last" to "Остання відповідь",
)

private val LABELS = mapOf(
    "lock" to "Закрити (на охорону)",
    "unlock" to "Відкрити (зняти з охорони)",
    "start" to "Запуск двигуна",
    "stop" to "Зупинка двигуна",
    "status" to "Статус",
    "panic" to "Сирена (знайти авто)",
    "gps" to "Координати",
    "balance" to "Баланс SIM",
)

private fun authenticate(activity: Activity, onOk: () -> Unit, onFail: (String) -> Unit) {
    try {
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle("Підтвердіть особу")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()
        prompt.authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) =
                    onFail("Не підтверджено: $errString")
            },
        )
    } catch (e: Exception) {
        onFail("Захист недоступний: ${e.message}")
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }
}

@Composable
private fun Screen() {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    var number by remember { mutableStateOf(Store.number(ctx)) }
    var bio by remember { mutableStateOf(Store.bio(ctx)) }
    val cards by Cards.flow.collectAsState()
    val loc by Cards.loc.collectAsState()
    var msg by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Action?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    LaunchedEffect(Unit) {
        Cards.load(ctx)
        WearCards.push(ctx, Cards.flow.value)
        perms.launch(
            arrayOf(
                Manifest.permission.SEND_SMS,
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.POST_NOTIFICATIONS,
            ),
        )
    }

    fun run(a: Action) {
        if (!a.risky) {
            msg = Sms.send(ctx, a.key)
            return
        }
        if (bio) {
            authenticate(activity, onOk = { confirm = a }, onFail = { msg = it })
        } else {
            confirm = a
        }
    }

    // risky command requested from the home-screen widget: same biometrics + confirmation
    LaunchedEffect(Unit) {
        val k = activity.intent.getStringExtra("cmd")
        if (k != null) {
            activity.intent.removeExtra("cmd")
            ACTIONS.firstOrNull { it.key == k && it.risky }?.let { run(it) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Авто", style = MaterialTheme.typography.headlineMedium)

        CARD_TITLES.forEach { (k, title) ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.labelLarge)
                    Text(cards[k] ?: "—")
                }
            }
        }
        if (msg.isNotEmpty()) Text(msg)
        loc?.let { url ->
            OutlinedButton(
                onClick = {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Відкрити останню позицію на карті") }
        }

        ACTIONS.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { a ->
                    Button(
                        onClick = { run(a) },
                        modifier = Modifier.weight(1f).height(72.dp),
                    ) { Text(a.label) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { msg = Sms.send(ctx, "status") },
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text("Оновити статус") }
            OutlinedButton(
                onClick = { msg = Sms.send(ctx, "balance") },
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text("Баланс SIM") }
        }

        TextButton(onClick = { showSettings = !showSettings }) {
            Text(if (showSettings) "Сховати налаштування" else "Налаштування")
        }
        if (showSettings) {
            OutlinedTextField(
                value = number,
                onValueChange = { number = it; Store.setNumber(ctx, it) },
                label = { Text("Номер SIM сигналізації") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(checked = bio, onCheckedChange = { bio = it; Store.setBio(ctx, it) })
                Text("Відбиток / PIN перед «Відкрити» і «Запустити»")
            }
            DEFAULT_CMDS.keys.forEach { key ->
                var v by remember { mutableStateOf(Store.cmd(ctx, key)) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = v,
                        onValueChange = { v = it; Store.setCmd(ctx, key, it) },
                        label = { Text(LABELS[key] ?: key) },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        v = DEFAULT_CMDS[key] ?: ""
                        Store.setCmd(ctx, key, v)
                    }) { Text("Стандарт") }
                }
            }
        }
    }

    confirm?.let { a ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("${a.label}?") },
            confirmButton = {
                TextButton(onClick = { msg = Sms.send(ctx, a.key); confirm = null }) { Text("Так") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Скасувати") } },
        )
    }
}

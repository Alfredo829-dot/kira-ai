package com.kiraai.app

import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.content.ClipboardManager
import android.content.ClipData
import android.provider.Settings
import android.provider.CalendarContract
import android.provider.AlarmClock
import android.net.Uri
import java.util.Locale
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.BatteryManager
import android.app.ActivityManager
import android.os.StatFs
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Ink = Color(0xFF15121B)
private val Panel = Color(0xFF211B2B)
private val Purple = Color(0xFFB65CFF)
private val Lilac = Color(0xFFE0B9FF)


data class DeviceStats(
    val ramAvailableMb: Long,
    val ramTotalMb: Long,
    val storageFreeGb: Double,
    val storageTotalGb: Double,
    val batteryPercent: Int
)

private fun readDeviceStats(context: Context): DeviceStats {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mem = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mem)
    val stat = StatFs(Environment.getDataDirectory().path)
    val free = stat.availableBytes / (1024.0 * 1024 * 1024)
    val total = stat.totalBytes / (1024.0 * 1024 * 1024)
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    return DeviceStats(
        ramAvailableMb = mem.availMem / (1024 * 1024),
        ramTotalMb = mem.totalMem / (1024 * 1024),
        storageFreeGb = free,
        storageTotalGb = total,
        batteryPercent = battery
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { KiraApp() }
    }
}

data class ChatMessage(val role: String, val content: String)

@Composable
fun KiraApp() {
    var accepted by rememberSaveable { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val messages = remember { mutableStateListOf<ChatMessage>() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val latestReply = messages.lastOrNull { it.role == "assistant" }?.content.orEmpty()
    var toolStatus by remember { mutableStateOf("Caja de herramientas lista.") }
    var experimentalMode by rememberSaveable { mutableStateOf(true) }
    val kiraUserId = remember(context) {
        val prefs = context.getSharedPreferences("kira_identity", Context.MODE_PRIVATE)
        prefs.getString("user_id", null) ?: java.util.UUID.randomUUID().toString().also {
            prefs.edit().putString("user_id", it).apply()
        }
    }
    val speechEngine = remember(context) {
        TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) { /* initialized by Android */ }
        }
    }
    DisposableEffect(speechEngine) {
        onDispose { speechEngine.stop(); speechEngine.shutdown() }
    }
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) draft = spoken
        toolStatus = if (spoken.isNullOrBlank()) "No se recibió dictado." else "Dictado listo; revísalo y envíalo."
    }
    var stats by remember { mutableStateOf(readDeviceStats(context)) }
    var screenStatus by remember { mutableStateOf("La pantalla no se está compartiendo.") }
    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        screenStatus = if (result.resultCode == Activity.RESULT_OK) {
            "Permiso concedido. La captura de pantalla está autorizada para esta sesión; el módulo de transmisión continua requiere activar el servicio de captura."
        } else {
            "No se concedió permiso para compartir la pantalla."
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Purple, background = Ink, surface = Panel,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            if (!accepted) {
                AgeGate(
                    onAccept = { accepted = true },
                    onExit = { accepted = false }
                )
            } else {
                Column(Modifier.fillMaxSize().padding(14.dp)) {
                    DevicePanel(stats = stats, onRefresh = { stats = readDeviceStats(context) },
                        onScreenCapture = {
                            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            projectionLauncher.launch(manager.createScreenCaptureIntent())
                        },
                        screenStatus = screenStatus)
                    Spacer(Modifier.height(8.dp))
                    KiraToolsPanel(
                        status = toolStatus,
                        onRemember = {
                            val text = messages.lastOrNull { it.role == "user" }?.content.orEmpty()
                            if (text.isBlank()) toolStatus = "No hay un mensaje reciente para guardar."
                            else scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { saveKiraMemory(text, kiraUserId) }
                                    toolStatus = "Recuerdo guardado en Kira Brain."
                                } catch (_: Exception) { toolStatus = "No pude guardar el recuerdo; revisa el servidor." }
                            }
                        },
                        onVoice = {
                            try {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla con Kira")
                                }
                                voiceLauncher.launch(intent)
                            } catch (_: Exception) { toolStatus = "No hay servicio de reconocimiento de voz disponible." }
                        },
                        onSpeak = {
                            if (latestReply.isBlank()) toolStatus = "Kira todavía no tiene una respuesta para leer."
                            else {
                                speechEngine.language = Locale("es", "MX")
                                speechEngine.speak(latestReply, TextToSpeech.QUEUE_FLUSH, null, "kira_last_reply")
                                toolStatus = "Leyendo la última respuesta."
                            }
                        },
                        onCopy = {
                            if (latestReply.isNotBlank()) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Respuesta de Kira", latestReply))
                                toolStatus = "Respuesta copiada al portapapeles."
                            } else toolStatus = "No hay respuesta para copiar."
                        },
                        onShare = {
                            if (latestReply.isNotBlank()) {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, latestReply)
                                }
                                context.startActivity(Intent.createChooser(share, "Compartir respuesta de Kira"))
                                toolStatus = "Abriendo opciones para compartir."
                            } else toolStatus = "No hay respuesta para compartir."
                        },
                        onSearch = {
                            val query = draft.ifBlank { latestReply }
                            if (query.isNotBlank()) {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))
                                context.startActivity(intent)
                                toolStatus = "Buscando en la web."
                            } else toolStatus = "Escribe algo para buscar."
                        },
                        onWifi = { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)); toolStatus = "Abriendo ajustes de Wi-Fi." },
                        onBattery = { context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)); toolStatus = "Abriendo ajustes de batería." },
                        onAppSettings = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))); toolStatus = "Abriendo ajustes de Kira." },
                        onAlarm = {
                            val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
                            try { context.startActivity(intent); toolStatus = "Abriendo tus alarmas." }
                            catch (_: Exception) { toolStatus = "No se encontró una aplicación de reloj." }
                        },
                        onCalendar = {
                            val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                                .putExtra(CalendarContract.Events.TITLE, "Recordatorio con Kira")
                            try { context.startActivity(intent); toolStatus = "Abriendo calendario para crear un evento." }
                            catch (_: Exception) { toolStatus = "No se encontró una aplicación de calendario." }
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("KIRA  😈💜", color = Lilac, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Text("Experimental · multiagente · +21", color = Color.LightGray, fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            messages.clear()
                            error = ""
                        }) { Text("Nuevo chat", color = Lilac) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Modo de razonamiento", color = Lilac, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(if (experimentalMode) "Planner + especialista + crítico" else "Chat directo", color = Color.LightGray, fontSize = 10.sp)
                        }
                        Switch(checked = experimentalMode, onCheckedChange = { experimentalMode = it })
                    }
                    Spacer(Modifier.height(12.dp))
                    if (messages.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("✦", color = Purple, fontSize = 54.sp)
                                Text("Hola… soy Kira 💜", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                                Text("¿Qué tienes en mente?", color = Color.LightGray)
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(messages) { msg -> MessageBubble(msg) }
                            if (busy) item { Text("Kira está escribiendo…", color = Lilac, fontSize = 13.sp) }
                        }
                    }
                    if (error.isNotBlank()) {
                        Text(error, color = Color(0xFFFF8B9A), fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(28.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = draft, onValueChange = { draft = it },
                            modifier = Modifier.weight(1f),
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                            decorationBox = { inner ->
                                Box {
                                    if (draft.isEmpty()) Text("Escribe a Kira…", color = Color.Gray)
                                    inner()
                                }
                            }
                        )
                        IconButton(
                            enabled = draft.isNotBlank() && !busy,
                            onClick = {
                                val text = draft.trim()
                                if (text.isNotEmpty()) {
                                    messages.add(ChatMessage("user", text))
                                    draft = ""
                                    busy = true
                                    error = ""
                                    scope.launch {
                                        try {
                                            val answer = withContext(Dispatchers.IO) {
                                                sendToKira(messages.toList(), experimentalMode, kiraUserId)
                                            }
                                            messages.add(ChatMessage("assistant", answer))
                                        } catch (e: Exception) {
                                            error = "No pude conectar con mi servidor. Revisa la URL y la conexión."
                                        } finally { busy = false }
                                    }
                                }
                            }
                        ) { Icon(Icons.Default.Send, contentDescription = "Enviar", tint = Purple) }
                    }
                    Text("Tus mensajes se envían al servidor configurado para generar respuestas.", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.padding(top = 7.dp))
                }
            }
        }
    }
}


@Composable
fun KiraToolsPanel(
    status: String,
    onRemember: () -> Unit,
    onVoice: () -> Unit,
    onSpeak: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSearch: () -> Unit,
    onWifi: () -> Unit,
    onBattery: () -> Unit,
    onAppSettings: () -> Unit,
    onAlarm: () -> Unit,
    onCalendar: () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("KIRA TOOLBOX · HERRAMIENTAS EXPERIMENTALES", color = Lilac, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("Voz, contenido y accesos rápidos del teléfono", color = Color.LightGray, fontSize = 10.sp)
                }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Cerrar" else "Abrir", color = Lilac)
                }
            }
            if (expanded) {
                val rows = listOf(
                    listOf("🧠 Guardar recuerdo", onRemember, "🎙 Dictar", onVoice),
                    listOf("🔊 Leer respuesta", onSpeak, "📋 Copiar respuesta", onCopy),
                    listOf("↗ Compartir respuesta", onShare, "🌐 Buscar en web", onSearch),
                    listOf("📶 Ajustes Wi-Fi", onWifi, "🔋 Ajustes batería", onBattery),
                    listOf("⚙ Ajustes de Kira", onAppSettings, "⏰ Ver alarmas", onAlarm)
                )
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ToolAction(row[0] as String, row[1] as () -> Unit, Modifier.weight(1f))
                        ToolAction(row[2] as String, row[3] as () -> Unit, Modifier.weight(1f))
                    }
                }
                ToolAction("📅 Crear evento", onCalendar, Modifier.fillMaxWidth())
                Text(status, color = Lilac, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp))
                Text("Las acciones externas se abren con aplicaciones del sistema; tú confirmas cada operación.", color = Color.Gray, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun ToolAction(label: String, action: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = action,
        modifier = modifier.padding(vertical = 2.dp).heightIn(min = 42.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 5.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Text(label, color = Lilac, fontSize = 10.sp, lineHeight = 12.sp)
    }
}

@Composable
fun AgeGate(onAccept: () -> Unit, onExit: () -> Unit) {
    var confirmed by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("KIRA", color = Lilac, fontSize = 42.sp, fontWeight = FontWeight.Black)
        Text("😈💜", fontSize = 42.sp)
        Spacer(Modifier.height(12.dp))
        Text("Un espacio para adultos", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text("Esta aplicación está destinada exclusivamente a personas de 21 años o más.", color = Color.LightGray)
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = confirmed, onCheckedChange = { confirmed = it }, colors = CheckboxDefaults.colors(checkedColor = Purple))
            Text("Confirmo que tengo 21 años o más.", color = Color.White)
        }
        Button(
            onClick = onAccept, enabled = confirmed,
            colors = ButtonDefaults.buttonColors(containerColor = Purple),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Entrar con Kira") }
        Text("La casilla es una declaración de edad, no una verificación de identidad.", color = Color.Gray, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
    }
}


@Composable
fun DevicePanel(
    stats: DeviceStats,
    onRefresh: () -> Unit,
    onScreenCapture: () -> Unit,
    screenStatus: String
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("KIRA PHONE ASSISTANT", color = Lilac, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Rendimiento y pantalla", color = Color.LightGray, fontSize = 11.sp)
                }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Ocultar" else "Herramientas", color = Lilac)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatChip("RAM libre", "${stats.ramAvailableMb} MB")
                StatChip("Almacenamiento", String.format("%.1f GB libres", stats.storageFreeGb))
                StatChip("Batería", "${stats.batteryPercent}%")
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Text("RAM total: ${stats.ramTotalMb} MB · Almacenamiento total: ${String.format("%.1f", stats.storageTotalGb)} GB",
                    color = Color.LightGray, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRefresh, modifier = Modifier.weight(1f)) {
                        Text("Actualizar datos", color = Lilac, fontSize = 11.sp)
                    }
                    Button(onClick = onScreenCapture, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                        Text("Compartir pantalla", fontSize = 11.sp)
                    }
                }
                Text("Capturas: permiso del sistema. La vista continua requiere un servicio de captura activo y visible.",
                    color = Color.LightGray, fontSize = 10.sp)
                Text(screenStatus, color = Lilac, fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun StatChip(label: String, value: String) {
    Column(Modifier.background(Color(0xFF30263D), RoundedCornerShape(10.dp)).padding(8.dp)) {
        Text(label, color = Color.LightGray, fontSize = 9.sp)
        Text(value, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun MessageBubble(message: ChatMessage) {
    val mine = message.role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 310.dp)
                .background(if (mine) Color(0xFF49305E) else Panel, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(if (mine) "Tú" else "Kira 💜", color = Lilac, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text(message.content, color = Color.White, fontSize = 15.sp)
        }
    }
}

private fun sendToKira(history: List<ChatMessage>, agentMode: Boolean, userId: String): String {
    val base = BuildConfig.CHAT_API_URL.removeSuffix("/chat")
    val endpoint = if (agentMode) "$base/agent" else BuildConfig.CHAT_API_URL
    val connection = (URL(endpoint).openConnection() as HttpURLConnection)
    connection.requestMethod = "POST"
    connection.connectTimeout = 20000
    connection.readTimeout = 120000
    connection.doOutput = true
    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
    connection.setRequestProperty("X-Kira-User-Id", userId)
    val array = JSONArray()
    history.takeLast(24).forEach { array.put(JSONObject().put("role", it.role).put("content", it.content)) }
    val payload = JSONObject().put("messages", array).toString()
    connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
    val code = connection.responseCode
    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
    val body = stream.bufferedReader().use { it.readText() }
    connection.disconnect()
    if (code !in 200..299) throw IllegalStateException("Server error $code: $body")
    val json = JSONObject(body)
    val reply = json.optString("reply").ifBlank { "Me quedé sin palabras. ¿Lo intentas otra vez?" }
    val plan = json.optString("plan")
    return if (plan.isNotBlank()) "🧠 PLAN MULTIAGENTE\n$plan\n\n💜 RESPUESTA DE KIRA\n$reply" else reply
}

private fun saveKiraMemory(content: String, userId: String) {
    val base = BuildConfig.CHAT_API_URL.removeSuffix("/chat")
    val connection = (URL("$base/memory").openConnection() as HttpURLConnection)
    connection.requestMethod = "POST"
    connection.connectTimeout = 15000
    connection.readTimeout = 20000
    connection.doOutput = true
    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
    connection.setRequestProperty("X-Kira-User-Id", userId)
    val payload = JSONObject().put("content", content).toString()
    connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
    val code = connection.responseCode
    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
    val body = stream.bufferedReader().use { it.readText() }
    connection.disconnect()
    if (code !in 200..299) throw IllegalStateException("Memory API error: $body")
}

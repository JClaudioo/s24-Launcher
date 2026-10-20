package br.joao.launcher.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * TV LG (webOS) pela rede de casa: o mesmo caminho do app LG ThinQ / LG TV Plus.
 * Conexão segura na porta 3001; na primeira vez a TV mostra um aviso pedindo permissão,
 * e a chave que ela devolve fica guardada no celular.
 * Para LIGAR a TV desligada usa o "Wake-on-LAN" (precisa de "Ligar via Wi-Fi" ativado na TV).
 */
class LgTv(
    context: Context,
    val ip: String = "192.168.31.77",
    private val mac: String = "F0:86:20:CC:90:72",
    private val onChange: () -> Unit = {},
) {
    private val prefs = context.getSharedPreferences("tv", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Estado lido da TV
    @Volatile var connected = false; private set
    @Volatile var waitingPermission = false; private set
    @Volatile var error: String? = null; private set
    @Volatile var volume = -1; private set
    @Volatile var muted = false; private set
    /** App em primeiro plano na TV (ex.: "com.webos.app.hdmi3"). */
    @Volatile var foreground = ""; private set
    /** Estado de energia que a TV informa: "Active", "Active Standby", "Suspend", "Screen Off"... */
    @Volatile var powerState = ""; private set
    /** Pedimos para desligar: mostra desligada na hora, sem esperar a conexão cair. */
    @Volatile private var turningOff = false
    /** Pedimos para ligar: mostra "Ligando…" até a TV responder (ou desistir). */
    @Volatile var startingUntil = 0L; private set

    /** Ligada de verdade: conectada, sem pedido de desligar e sem estar em espera. */
    val isOn: Boolean
        get() = connected && !turningOff && (powerState.isEmpty() || powerState == "Active" || powerState == "Screen Off")

    val starting: Boolean get() = !isOn && System.currentTimeMillis() < startingUntil

    private val client: OkHttpClient by lazy {
        // A TV usa um certificado próprio, sem autoridade: aceitamos só este endereço da rede de casa
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), SecureRandom()) }
        OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory, trust)
            .hostnameVerifier { host, _ -> host == ip }
            .connectTimeout(3, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    private var ws: WebSocket? = null
    private var pointer: WebSocket? = null
    private var registered = false
    private val ids = AtomicInteger(1)
    private val callbacks = ConcurrentHashMap<String, (JSONObject?) -> Unit>()
    private val queue = mutableListOf<String>()

    // ------------------------------------------------------------------ conexão

    @Synchronized
    fun connect() {
        if (ws != null) return
        error = null
        turningOff = false
        ws = client.newWebSocket(Request.Builder().url("wss://$ip:3001").build(), listener)
    }

    @Synchronized
    fun disconnect() {
        ws?.close(1000, null)
        pointer?.close(1000, null)
        ws = null
        pointer = null
        registered = false
        connected = false
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send(registerMessage())
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
            val type = msg.optString("type")
            val id = msg.optString("id")
            val payload = msg.optJSONObject("payload")
            when {
                type == "registered" -> {
                    payload?.optString("client-key")?.takeIf { it.isNotBlank() }?.let {
                        prefs.edit().putString("lg_key", it).apply()
                    }
                    registered = true
                    connected = true
                    waitingPermission = false
                    afterRegister()
                }
                id == "reg0" && payload?.optString("pairingType") == "PROMPT" -> {
                    waitingPermission = true
                    onChange()
                }
                type == "error" && id == "reg0" -> {
                    error = msg.optString("error").ifBlank { "A TV recusou a conexão" }
                    waitingPermission = false
                    onChange()
                }
                else -> callbacks[id]?.let { cb ->
                    if (!id.startsWith("sub")) callbacks.remove(id)
                    cb(if (type == "error") null else payload)
                }
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = closed(webSocket)
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = closed(webSocket)
    }

    @Synchronized
    private fun closed(socket: WebSocket) {
        if (socket != ws) return
        ws = null
        pointer?.close(1000, null)
        pointer = null
        registered = false
        connected = false
        waitingPermission = false
        onChange()
    }

    private fun registerMessage(): String {
        val perms = JSONArray(
            listOf(
                "LAUNCH", "LAUNCH_WEBAPP", "APP_TO_APP", "CONTROL_AUDIO", "CONTROL_DISPLAY",
                "CONTROL_INPUT_JOYSTICK", "CONTROL_INPUT_MEDIA_PLAYBACK", "CONTROL_INPUT_TV",
                "CONTROL_MOUSE_AND_KEYBOARD", "CONTROL_POWER", "CONTROL_TV_SCREEN", "CONTROL_INPUT_TEXT",
                "READ_APP_STATUS", "READ_CURRENT_CHANNEL", "READ_INPUT_DEVICE_LIST", "READ_INSTALLED_APPS",
                "READ_NETWORK_STATE", "READ_POWER_STATE", "READ_RUNNING_APPS", "READ_SETTINGS",
                "READ_TV_CURRENT_TIME", "WRITE_NOTIFICATION_TOAST", "WRITE_SETTINGS", "TEST_SECURE",
            ),
        )
        val payload = JSONObject()
            .put("forcePairing", false)
            .put("pairingType", "PROMPT")
            .put(
                "manifest",
                JSONObject()
                    .put("manifestVersion", 1)
                    .put("appVersion", "1.1")
                    .put("permissions", perms),
            )
        prefs.getString("lg_key", null)?.let { payload.put("client-key", it) }
        return JSONObject().put("type", "register").put("id", "reg0").put("payload", payload).toString()
    }

    private fun afterRegister() {
        // Volume e entrada atuais, avisando quando mudam
        subscribe("ssap://audio/getVolume") { p ->
            val st = p?.optJSONObject("volumeStatus")
            volume = st?.optInt("volume", -1) ?: p?.optInt("volume", -1) ?: -1
            muted = st?.optBoolean("muteStatus") ?: p?.optBoolean("muted") ?: false
            onChange()
        }
        subscribe("ssap://com.webos.applicationManager/getForegroundAppInfo") { p ->
            foreground = p?.optString("appId").orEmpty()
            onChange()
        }
        startingUntil = 0
        subscribe("ssap://com.webos.service.tvpower/power/getPowerState") { p ->
            powerState = p?.optString("state").orEmpty()
            onChange()
        }
        // Canal das teclas (setas, OK, voltar, início, menu, cursor)
        request("ssap://com.webos.service.networkinput/getPointerInputSocket") { p ->
            val path = p?.optString("socketPath").orEmpty()
            if (path.isNotBlank()) {
                // A TV responde ws://IP:3000/...; nas TVs novas só a porta segura funciona
                val secure = path.replace(Regex("^ws://[^/]+"), "wss://$ip:3001")
                pointer = client.newWebSocket(Request.Builder().url(secure).build(), object : WebSocketListener() {})
            }
        }
        synchronized(queue) {
            queue.forEach { ws?.send(it) }
            queue.clear()
        }
        onChange()
    }

    // ------------------------------------------------------------------ pedidos

    private fun request(uri: String, payload: JSONObject? = null, cb: ((JSONObject?) -> Unit)? = null) {
        val id = "req" + ids.getAndIncrement()
        if (cb != null) callbacks[id] = cb
        val msg = JSONObject().put("type", "request").put("id", id).put("uri", uri)
        if (payload != null) msg.put("payload", payload)
        send(msg.toString())
    }

    private fun subscribe(uri: String, cb: (JSONObject?) -> Unit) {
        val id = "sub" + ids.getAndIncrement()
        callbacks[id] = cb
        send(JSONObject().put("type", "subscribe").put("id", id).put("uri", uri).toString())
    }

    private fun send(text: String) {
        val socket = ws
        if (socket != null && registered) {
            socket.send(text)
        } else {
            synchronized(queue) { if (queue.size < 20) queue.add(text) }
            connect()
        }
    }

    // ------------------------------------------------------------------ comandos

    /** Botões do controle: UP, DOWN, LEFT, RIGHT, ENTER, BACK, HOME, MENU, PLAY, PAUSE, REWIND, FASTFORWARD. */
    fun button(name: String) {
        val p = pointer
        if (p != null) p.send("type:button\nname:$name\n\n") else connect()
    }

    /** Cursor da TV (touchpad): mover e clicar. */
    fun move(dx: Int, dy: Int) {
        pointer?.send("type:move\ndx:$dx\ndy:$dy\ndown:0\n\n")
    }

    fun click() {
        pointer?.send("type:click\n\n")
    }

    fun volumeUp() = request("ssap://audio/volumeUp")
    fun volumeDown() = request("ssap://audio/volumeDown")
    fun setMute(on: Boolean) = request("ssap://audio/setMute", JSONObject().put("mute", on))
    fun turnOff() {
        request("ssap://system/turnOff")
        if (connected) {
            turningOff = true
            onChange()
            // fecha a conexão logo depois do pedido, em vez de esperar ela cair sozinha
            scope.launch {
                Thread.sleep(1200)
                disconnect()
                onChange()
            }
        }
    }

    /** Entrada HDMI 1, 2 ou 3 (abre o app da entrada, o jeito mais confiável no webOS). */
    fun input(hdmi: Int) = request("ssap://system.launcher/launch", JSONObject().put("id", "com.webos.app.hdmi$hdmi"))

    /** Teclado: escreve no campo de texto aberto na TV e, se pedir, aperta "OK/Buscar". */
    fun typeText(text: String, enter: Boolean) {
        request("ssap://com.webos.service.ime/insertText", JSONObject().put("text", text).put("replace", 0))
        if (enter) request("ssap://com.webos.service.ime/sendEnterKey")
    }

    fun toast(text: String) =request("ssap://system.notifications/createToast", JSONObject().put("message", text))

    /** Liga a TV desligada pelo Wi-Fi (pacote "mágico" com o endereço MAC dela). */
    fun wake() {
        startingUntil = System.currentTimeMillis() + 20_000
        onChange()
        scope.launch {
            runCatching {
                val macBytes = mac.split(":", "-").map { it.toInt(16).toByte() }.toByteArray()
                val packet = ByteArray(6 + 16 * 6)
                for (i in 0 until 6) packet[i] = 0xFF.toByte()
                for (i in 0 until 16) System.arraycopy(macBytes, 0, packet, 6 + i * 6, 6)
                DatagramSocket().use { s ->
                    s.broadcast = true
                    val targets = listOf("255.255.255.255", ip.substringBeforeLast('.') + ".255", ip)
                    repeat(3) {
                        targets.forEach { t ->
                            s.send(DatagramPacket(packet, packet.size, InetAddress.getByName(t), 9))
                        }
                        Thread.sleep(150)
                    }
                }
            }
            // Dá tempo da TV ligar a rede e tenta conectar
            // Dá tempo da TV ligar a rede e tenta conectar algumas vezes
            repeat(5) {
                Thread.sleep(3000)
                if (connected) return@launch
                connect()
            }
            onChange()
        }
    }

    /** Qual aparelho está na tela: "Switch", "PS5", "TV box" ou o app da própria TV. */
    fun inputName(): String = when {
        foreground.endsWith("hdmi1") -> "Switch"
        foreground.endsWith("hdmi2") -> "PS5"
        foreground.endsWith("hdmi3") -> "TV box"
        foreground.isBlank() -> ""
        else -> "app da TV"
    }

    fun inputNumber(): Int = when {
        foreground.endsWith("hdmi1") -> 1
        foreground.endsWith("hdmi2") -> 2
        foreground.endsWith("hdmi3") -> 3
        else -> 0
    }
}

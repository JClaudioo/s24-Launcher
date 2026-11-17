package br.joao.launcher.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Um despertador do Echo. days = dias da semana em bits (bit 0 = domingo); 0 = só uma vez. */
data class EchoAlarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Int,
    val daysText: String,
    val enabled: Boolean,
) {
    val time: String get() = "%02d:%02d".format(hour, minute)
}

/** Estado do Echo (Modo Casa), lido pela rede de casa. */
data class CasaState(
    val acConfigured: Boolean,
    val acOn: Boolean,
    val acTarget: Int,
    val acRoom: Int?,
    val acMode: String,
    val acModeLabel: String,
    val acFanLabel: String,
    val acSleep: Boolean,
    val acTurbo: Boolean,
    val musicActive: Boolean,
    val musicPlaying: Boolean,
    val musicTitle: String,
    val musicArtist: String,
    val volume: Int,
    /** Echo pediu para permitir este celular (3.2): aguardando o toque em "Permitir" no Echo. */
    val pairing: Boolean = false,
    /** Tela do Echo apagada (modo noturno). */
    val night: Boolean = false,
    /** Hora em que o ar desliga sozinho ("04:00") ou "" (3.2). */
    val acOffAt: String = "",
    /** Timer do Echo (3.2): "idle", "running" ou "paused", e o que falta em ms quando foi lido. */
    val timerState: String = "idle",
    val timerLeftMs: Long = 0,
    val timerTotalMs: Long = 0,
    val readAt: Long = android.os.SystemClock.elapsedRealtime(),
    /** Posição e duração da música no Echo, em ms (quando foi lido). */
    val musicPositionMs: Long = 0,
    /** Código da música no YouTube (para buscar a capa). */
    val musicId: String = "",
    val musicDurationMs: Long = 0,
    /** Despertadores do Echo; null = Echo antigo, sem esse recurso pela rede. */
    val alarms: List<EchoAlarm>? = null,
    /** Próximo despertador: "06:30" e "amanhã (ter)", ou "" se nenhum ligado. */
    val nextAlarmTime: String = "",
    val nextAlarmWhen: String = "",
    /** Celular tocando no Echo pelo Bluetooth agora (Echo 3.10); null = Echo antigo. */
    val btConnected: Boolean? = null,
    /**
     * Spotify rodando no próprio Echo (Echo 4.3). O Echo tem 1 GB de memória e o Android fecha o
     * Spotify depois de um tempo parado; quando ele está fechado, o Echo não aparece na lista de
     * caixas de som do celular, e o cartão Música oferece o botão "Acordar".
     */
    val spotifyInstalled: Boolean = false,
    val spotifyAlive: Boolean = false,
    val spotifyOpening: Boolean = false,
) {
    /** Tempo restante do timer agora (conta o tempo desde a leitura, se estiver rodando). */
    fun timerLeftNow(): Long {
        if (timerState != "running") return timerLeftMs
        return (timerLeftMs - (android.os.SystemClock.elapsedRealtime() - readAt)).coerceAtLeast(0)
    }

    companion object {
        fun from(j: JSONObject): CasaState {
            val ac = j.optJSONObject("ac") ?: JSONObject()
            val m = j.optJSONObject("music") ?: JSONObject()
            val t = j.optJSONObject("timer") ?: JSONObject()
            val next = j.optJSONObject("nextAlarm")
            val sp = j.optJSONObject("spotify") ?: JSONObject()
            val alarms = j.optJSONArray("alarms")?.let { arr ->
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    EchoAlarm(
                        id = o.optInt("id"),
                        hour = o.optInt("hour"),
                        minute = o.optInt("minute"),
                        days = o.optInt("days"),
                        daysText = o.optString("daysText"),
                        enabled = o.optBoolean("enabled", true),
                    )
                }
            }
            return CasaState(
                acConfigured = ac.optBoolean("configured"),
                acOn = ac.optBoolean("on"),
                acTarget = ac.optInt("target", 23),
                acRoom = if (ac.isNull("room") || !ac.has("room")) null else ac.optInt("room"),
                acMode = ac.optString("mode", "cold"),
                acModeLabel = ac.optString("modeLabel", "Frio"),
                acFanLabel = ac.optString("fanLabel", "Auto"),
                acSleep = ac.optBoolean("sleep"),
                acTurbo = ac.optBoolean("turbo"),
                musicActive = m.optBoolean("active"),
                musicPlaying = m.optBoolean("playing"),
                musicTitle = m.optString("title"),
                musicArtist = m.optString("artist"),
                volume = j.optInt("volume", 0),
                pairing = j.optBoolean("pairing"),
                night = j.optBoolean("night"),
                acOffAt = ac.optString("offAt"),
                timerState = t.optString("state", "idle"),
                timerLeftMs = t.optLong("left"),
                timerTotalMs = t.optLong("total"),
                musicPositionMs = m.optLong("position"),
                musicId = m.optString("id"),
                musicDurationMs = m.optLong("duration").coerceAtLeast(0),
                alarms = alarms,
                nextAlarmTime = next?.optString("time").orEmpty(),
                nextAlarmWhen = next?.optString("when").orEmpty(),
                btConnected = j.optJSONObject("bt")?.optBoolean("connected"),
                spotifyInstalled = sp.optBoolean("installed"),
                spotifyAlive = sp.optBoolean("alive"),
                spotifyOpening = sp.optBoolean("opening"),
            )
        }
    }
}

/**
 * Conversa com o launcher do Echo Show (versão 3.1.1 ou mais nova) pela rede de casa.
 * Acha o Echo sozinho pelo anúncio "_echocasa._tcp" (NSD); o último endereço fica guardado,
 * e dá para digitar o IP na mão pelo menu da gaveta.
 */
class CasaClient(private val context: Context) {
    private val prefs = context.getSharedPreferences("casa", Context.MODE_PRIVATE)
    private val scope: CoroutineScope = MainScope()

    private val _state = MutableStateFlow<CasaState?>(null)
    /** Último estado do Echo; null = Echo fora de alcance (fora de casa ou desligado). */
    val state: StateFlow<CasaState?> = _state

    private var poller: Job? = null
    private var nsd: NsdManager? = null
    private var discovery: NsdManager.DiscoveryListener? = null

    var host: String?
        get() = prefs.getString("host", null)
        set(value) { prefs.edit().putString("host", value?.trim()?.ifBlank { null }).apply() }

    /** Começa a acompanhar o Echo (a cada 4 s enquanto a tela inicial estiver aberta). */
    fun start() {
        discover()
        if (poller?.isActive == true) return
        poller = scope.launch {
            while (isActive) {
                refresh()
                delay(4000)
            }
        }
    }

    fun stop() {
        poller?.cancel()
        poller = null
        discovery?.let { d -> runCatching { nsd?.stopServiceDiscovery(d) } }
        discovery = null
    }

    /** Lê o estado do Echo. Com [ac] = true, pede também para o Echo consultar o ar na hora. */
    suspend fun refresh(ac: Boolean = false) {
        _state.value = request(if (ac) "/status?refresh=1" else "/status")
    }

    /** Resposta crua do Echo (para o "Tocar no Echo" acompanhar o pedido). */
    suspend fun call(path: String): JSONObject? = withContext(Dispatchers.IO) {
        val h = host ?: return@withContext null
        runCatching {
            val conn = URL("http://$h:$PORT${withDevice(path)}").openConnection() as HttpURLConnection
            conn.connectTimeout = 2000
            conn.readTimeout = 4000
            try {
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /** Envia um comando e devolve o novo estado (null se o Echo não respondeu). */
    suspend fun sendNow(path: String): CasaState? = request(path)?.also { _state.value = it }

    /** Envia um comando (ex.: "/ac?power=toggle") e já atualiza o estado com a resposta. */
    fun send(path: String) {
        scope.launch {
            request(path)?.let { _state.value = it }
        }
    }

    fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    /** Código deste celular para a senha do receptor (3.2): criado uma vez e guardado. */
    private val deviceId: String by lazy {
        prefs.getString("dev", null) ?: java.util.UUID.randomUUID().toString().replace("-", "").take(16)
            .also { prefs.edit().putString("dev", it).apply() }
    }

    private val deviceName: String by lazy {
        runCatching { android.provider.Settings.Global.getString(context.contentResolver, "device_name") }.getOrNull()
            ?: android.os.Build.MODEL
    }

    /** Todo pedido leva o código e o nome do celular (o Echo pergunta na tela na primeira vez). */
    private fun withDevice(path: String): String =
        path + (if (path.contains("?")) "&" else "?") + "dev=$deviceId&devname=${encode(deviceName)}"

    private suspend fun request(path: String): CasaState? = withContext(Dispatchers.IO) {
        val h = host ?: return@withContext null
        runCatching {
            val conn = URL("http://$h:$PORT${withDevice(path)}").openConnection() as HttpURLConnection
            conn.connectTimeout = 1500
            conn.readTimeout = 3500
            try {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                CasaState.from(JSONObject(text))
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /** Procura o Echo na rede (anúncio NSD) e guarda o endereço quando acha. */
    @Suppress("DEPRECATION")
    private fun discover() {
        if (discovery != null) return
        val manager = context.getSystemService(NsdManager::class.java) ?: return
        nsd = manager
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { discovery = null }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("_echocasa")) return
                runCatching {
                    manager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val ip = info.host?.hostAddress ?: return
                            if (ip.contains(":")) return // só IPv4
                            host = ip
                            scope.launch { refresh() }
                        }
                    })
                }
            }
        }
        discovery = listener
        runCatching { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { discovery = null }
    }

    companion object {
        const val PORT = 8765
        const val SERVICE_TYPE = "_echocasa._tcp"
    }
}

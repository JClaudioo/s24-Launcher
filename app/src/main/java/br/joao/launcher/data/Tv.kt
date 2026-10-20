package br.joao.launcher.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** O que o painel mostra das duas TVs. */
data class TvState(
    val lgOn: Boolean = false,
    val lgWaitingPermission: Boolean = false,
    val lgError: String? = null,
    val lgVolume: Int = -1,
    val lgMuted: Boolean = false,
    /** Entrada HDMI na tela (1 Switch, 2 PS5, 3 TV box) ou 0 = app da própria TV. */
    val lgInput: Int = 0,
    val lgInputName: String = "",
    /** Pediu para ligar e a TV ainda não respondeu. */
    val lgStarting: Boolean = false,
    val box: AndroidTvRemote.Status = AndroidTvRemote.Status.OFF,
    val boxError: String? = null,
    val boxOn: Boolean = true,
    val boxVolume: Int = -1,
    val boxMuted: Boolean = false,
    /** Hora (System.currentTimeMillis) em que a TV desliga sozinha, ou 0. */
    val sleepAt: Long = 0,
)

/** Controle das TVs direto do celular, pela rede de casa (não passa pelo Echo). */
class TvHub(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val prefs = app.getSharedPreferences("tv", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(TvState(sleepAt = sleepAt(app)))
    val state: StateFlow<TvState> = _state

    val lg = LgTv(app, onChange = { publish() })
    val box = AndroidTvRemote(app, onChange = { publish() })

    private fun publish() {
        val at = sleepAt(app)
        _state.value = TvState(
            lgOn = lg.isOn,
            lgWaitingPermission = lg.waitingPermission,
            lgError = lg.error,
            lgVolume = lg.volume,
            lgMuted = lg.muted,
            lgInput = lg.inputNumber(),
            lgInputName = lg.inputName(),
            lgStarting = lg.starting,
            box = box.status,
            boxError = box.error,
            boxOn = box.powered,
            boxVolume = if (box.volumeMax > 0 && box.volume >= 0) box.volume * 100 / box.volumeMax else -1,
            boxMuted = box.muted,
            sleepAt = if (at > System.currentTimeMillis()) at else 0,
        )
    }

    /** Conecta nas duas (chamado enquanto o painel está aberto; não faz nada se já conectadas). */
    fun ensure() {
        if (!lg.connected) lg.connect()
        // Sem pareamento, connect() só marca "falta parear"
        if (box.status == AndroidTvRemote.Status.OFF) box.connect()
        publish()
    }

    fun stop() {
        lg.disconnect()
        box.disconnect()
        publish()
    }

    /** Pareamento da TV box: o resultado volta na thread principal. */
    fun submitBoxCode(code: String, result: (Boolean) -> Unit) = box.submitCode(code) { ok -> main.post { result(ok) } }

    fun lgPower() {
        if (lg.isOn) lg.turnOff() else lg.wake()
    }

    // ------------------------------------------------------------------ desligar em…

    /** Desliga a TV LG daqui a [minutes] minutos (0 = cancela). */
    fun setSleep(minutes: Int) {
        val am = app.getSystemService(AlarmManager::class.java)
        val pi = sleepIntent(app)
        am.cancel(pi)
        if (minutes <= 0) {
            prefs.edit().putLong("sleep_at", 0).apply()
        } else {
            val at = System.currentTimeMillis() + minutes * 60_000L
            prefs.edit().putLong("sleep_at", at).apply()
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
        publish()
    }

    companion object {
        fun sleepAt(ctx: Context) = ctx.getSharedPreferences("tv", Context.MODE_PRIVATE).getLong("sleep_at", 0)

        private fun sleepIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
            ctx, 41, Intent(ctx, TvSleepReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Hora do "Desligar em…": conecta na TV LG e manda desligar. */
class TvSleepReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.getSharedPreferences("tv", Context.MODE_PRIVATE).edit().putLong("sleep_at", 0).apply()
        val pending = goAsync()
        val tv = LgTv(context.applicationContext)
        // O pedido fica na fila até a conexão abrir; depois de alguns segundos encerra
        tv.turnOff()
        Handler(Looper.getMainLooper()).postDelayed({
            tv.disconnect()
            pending.finish()
        }, 8000)
    }
}

package br.joao.launcher.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import br.joao.launcher.MainActivity
import br.joao.launcher.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Avisos do São Paulo: começou, gol (a favor e contra) e fim.
 * Não fica consultando o dia todo: um alarme às 9h procura o jogo do dia; na hora do jogo,
 * um alarme por minuto confere o placar até o apito final.
 */
object SpAlerts {
    private const val CHANNEL = "jogos_sp"
    private const val ACT_SCAN = "br.joao.launcher.SP_SCAN"
    private const val ACT_WATCH = "br.joao.launcher.SP_WATCH"
    const val EXTRA_OPEN_JOGOS = "abrir_jogos"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("sp_alertas", Context.MODE_PRIVATE)

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Jogos do São Paulo", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Começo, gols e fim dos jogos do São Paulo"
                enableLights(true)
                lightColor = Color.RED
            },
        )
    }

    private fun pending(ctx: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code, Intent(ctx, SpAlertReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Procura diária às 9h (aproximada, para gastar pouca bateria). */
    fun scheduleDaily(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        var next = ZonedDateTime.now(Jogos.zone).withHour(9).withMinute(0).withSecond(0).withNano(0)
        if (next.isBefore(ZonedDateTime.now(Jogos.zone))) next = next.plusDays(1)
        am.setInexactRepeating(
            AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), AlarmManager.INTERVAL_DAY,
            pending(ctx, ACT_SCAN, 7101),
        )
    }

    private fun setExact(ctx: Context, atMs: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx, ACT_WATCH, 7102)
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pi)
    }

    private fun cancelWatch(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx, ACT_WATCH, 7102))
    }

    /** Chamado sempre que o launcher carrega os jogos de hoje: marca o alarme do jogo do São Paulo. */
    fun plan(ctx: Context, today: List<Game>) {
        val g = today.firstOrNull { it.isSaoPaulo && it.sport == Sport.FUTEBOL } ?: return
        val p = prefs(ctx)
        p.edit().putString("league", g.league.path).putString("id", g.id)
            .putString("date", g.start.toLocalDate().toString()).putLong("start", g.start.toInstant().toEpochMilli()).apply()
        when (g.state) {
            GameState.POST -> if (p.getString("done", "") != g.id) check(ctx, g) else cancelWatch(ctx)
            GameState.LIVE -> {
                check(ctx, g)
                setExact(ctx, System.currentTimeMillis() + 60_000L)
            }
            GameState.PRE -> setExact(ctx, maxOf(System.currentTimeMillis() + 30_000L, g.start.toInstant().toEpochMilli() - 60_000L))
        }
    }

    /** Compara com o último placar visto e avisa o que mudou. */
    fun check(ctx: Context, g: Game) {
        val p = prefs(ctx)
        val key = "g_${g.id}"
        val last = p.getString(key, null)
        val spHome = Jogos.isSaoPaulo(g.a.name)
        val sp = if (spHome) g.a else g.b
        val opp = if (spHome) g.b else g.a
        val spGoals = sp.score.toIntOrNull() ?: 0
        val oppGoals = opp.score.toIntOrNull() ?: 0
        val now = "${g.state}|$spGoals|$oppGoals"
        if (last == now) return
        p.edit().putString(key, now).apply()
        // primeira vez que vê o jogo já começado (celular estava desligado): só guarda, sem avisar o passado
        if (last == null && g.state != GameState.PRE) {
            if (g.state == GameState.POST) p.edit().putString("done", g.id).apply()
            return
        }
        val (lState, lSp, lOpp) = last?.split("|")?.let { Triple(it[0], it[1].toIntOrNull() ?: 0, it[2].toIntOrNull() ?: 0) }
            ?: Triple(GameState.PRE.name, 0, 0)
        val placar = "${g.a.name} ${g.a.score.ifBlank { "0" }} × ${g.b.score.ifBlank { "0" }} ${g.b.name}"
        val tv = g.channels.take(2).joinToString(" · ")

        if (g.state != GameState.PRE && lState == GameState.PRE.name) {
            post(ctx, 1, "Começou: ${g.a.name} × ${g.b.name}", listOf(g.comp, tv).filter { it.isNotBlank() }.joinToString(" · "))
        }
        if (g.state != GameState.PRE) {
            if (spGoals > lSp) {
                val who = g.scorers.lastOrNull().orEmpty()
                post(ctx, 2, "GOL DO SÃO PAULO! $spGoals–$oppGoals", listOf(placar, who).filter { it.isNotBlank() }.joinToString(" · "))
            } else if (oppGoals > lOpp) {
                post(ctx, 2, "Gol do ${opp.name} · $spGoals–$oppGoals", placar)
            }
        }
        if (g.state == GameState.POST && lState != GameState.POST.name) {
            val res = when {
                spGoals > oppGoals -> "Vitória do São Paulo"
                spGoals < oppGoals -> "Derrota do São Paulo"
                sp.classified -> "Empate · São Paulo classificado"
                else -> "Empate"
            }
            post(ctx, 3, "Fim: $placar", res)
            p.edit().putString("done", g.id).apply()
            cancelWatch(ctx)
        }
    }

    /** Aviso de um jogo seguido pelo sininho (fora o São Paulo, que já tem os avisos acima). */
    fun postSeguido(ctx: Context, gameId: String, title: String, text: String) {
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel("jogos_seguidos") == null) {
            nm.createNotificationChannel(NotificationChannel("jogos_seguidos", "Jogos seguidos", NotificationManager.IMPORTANCE_HIGH))
        }
        val open = PendingIntent.getActivity(
            ctx, 7201, Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN_JOGOS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = android.app.Notification.Builder(ctx, "jogos_seguidos")
            .setSmallIcon(R.drawable.ic_app)
            .setContentTitle(title)
            .setContentText(text)
            .setColor(Color.rgb(0xE0, 0x35, 0x2C))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(7400 + (gameId.hashCode() and 0xFF), n)
    }

    private fun post(ctx: Context, id: Int, title: String, text: String) {
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 7200, Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN_JOGOS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = android.app.Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_app)
            .setContentTitle(title)
            .setContentText(text)
            .setColor(Color.rgb(0xE0, 0x35, 0x2C))
            .setCategory(android.app.Notification.CATEGORY_EVENT)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(7300 + id, n)
    }

    // ------------------------------------------------------------------ receptor dos alarmes

    internal fun onAlarm(ctx: Context, action: String?, done: () -> Unit) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (action == ACT_SCAN) scan(ctx) else watch(ctx)
            } catch (e: Throwable) {
                // sem internet: tenta de novo daqui a 2 minutos se o jogo for agora
                if (action == ACT_WATCH) setExact(ctx, System.currentTimeMillis() + 120_000L)
            } finally {
                done()
            }
        }
    }

    private fun scan(ctx: Context) {
        val day = Jogos.today()
        val games = Jogos.soccer.flatMap { l -> runCatching { Jogos.fetchLeague(l, day) }.getOrDefault(emptyList()) }
        plan(ctx, games)
    }

    private fun watch(ctx: Context) {
        val p = prefs(ctx)
        val path = p.getString("league", null) ?: return
        val id = p.getString("id", null) ?: return
        val date = p.getString("date", null)?.let { LocalDate.parse(it) } ?: return
        val start = p.getLong("start", 0L)
        // 4h depois do início, desiste
        if (System.currentTimeMillis() > start + 4 * 3600_000L) return
        val league = Jogos.leagues.firstOrNull { it.path == path } ?: return
        val g = Jogos.fetchLeague(league, date).firstOrNull { it.id == id } ?: return
        check(ctx, g)
        when (g.state) {
            GameState.POST -> cancelWatch(ctx)
            GameState.LIVE -> setExact(ctx, System.currentTimeMillis() + 60_000L)
            GameState.PRE -> setExact(ctx, maxOf(System.currentTimeMillis() + 60_000L, g.start.toInstant().toEpochMilli() - 60_000L))
        }
    }
}

class SpAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // lembrete 15 min antes de um jogo seguido
        if (intent.action == Lembretes.ACT) {
            Lembretes.disparou(context.applicationContext, intent)
            return
        }
        val result = goAsync()
        SpAlerts.onAlarm(context.applicationContext, intent.action) { result.finish() }
    }
}

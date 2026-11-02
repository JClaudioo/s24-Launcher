package br.joao.launcher.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate

/**
 * Times sempre seguidos (sininho já ligado em todo jogo deles), onde procurar o próximo jogo
 * e de qual tabela tirar a posição. Para incluir outro time, é só acrescentar aqui.
 */
class TimeFixo(val nome: String, val chave: String, val tabela: String, val ligas: List<String>)

object TimesFixos {
    val todos = listOf(
        TimeFixo(
            "São Paulo", "sao paulo", "soccer/bra.1",
            listOf("soccer/bra.1", "soccer/bra.copa_do_brazil", "soccer/conmebol.libertadores", "soccer/conmebol.sudamericana", "soccer/bra.camp.paulista"),
        ),
        TimeFixo("Liverpool", "liverpool", "soccer/eng.1", listOf("soccer/eng.1", "soccer/uefa.champions", "soccer/eng.fa", "soccer/eng.league_cup")),
    )

    fun de(nomeTime: String): TimeFixo? {
        val n = Jogos.norm(nomeTime)
        return todos.firstOrNull { n == it.chave || n.startsWith(it.chave + " ") }
    }

    fun doJogo(g: Game): TimeFixo? = if (g.sport != Sport.FUTEBOL) null else de(g.a.name) ?: de(g.b.name)
}

/** Tabelas que dá para abrir (chips da tela Tabela). */
val TABELAS = listOf(
    "soccer/bra.1" to "Brasileirão",
    "soccer/eng.1" to "Premier",
    "soccer/conmebol.libertadores" to "Libertadores",
    "basketball/nba" to "NBA",
    "racing/f1" to "F1",
)

data class LinhaTabela(
    val pos: Int, val nome: String, val sigla: String, val logo: String?,
    val j: String, val sg: String, val pts: String, val v: String, val d: String, val pct: String, val cor: Long?,
)

data class GrupoTabela(val nome: String, val linhas: List<LinhaTabela>)
data class Tabela(val path: String, val grupos: List<GrupoTabela>, val at: Long) {
    val nba get() = path.contains("nba")
    val f1 get() = path.contains("f1")
}

data class Posicao(val pos: Int, val pts: String, val tabela: String)

data class Lance(val min: String, val gol: Boolean, val amarelo: Boolean, val vermelho: Boolean, val quem: String, val casa: Boolean)
data class Estat(val nome: String, val a: String, val b: String)
data class Escalacao(val time: String, val formacao: String, val titulares: List<String>)
data class Detalhe(val lances: List<Lance>, val est: List<Estat>, val escal: List<Escalacao>)

/** Próximo jogo e posição dos times fixos, resumo de ontem, tabelas e detalhes do jogo (ESPN). */
class ExtrasRepository {
    private val _proximos = MutableStateFlow<List<Game>>(emptyList())
    val proximos: StateFlow<List<Game>> = _proximos
    private val _ontem = MutableStateFlow<List<Game>>(emptyList())
    val ontem: StateFlow<List<Game>> = _ontem
    private val _posicoes = MutableStateFlow<Map<String, Posicao>>(emptyMap())
    val posicoes: StateFlow<Map<String, Posicao>> = _posicoes
    private val tabelas = HashMap<String, Tabela>()
    private var extrasAt = 0L

    private fun liga(path: String): League = Jogos.leagues.firstOrNull { it.path == path }
        ?: League(path, mapOf("soccer/eng.fa" to "FA Cup", "soccer/eng.league_cup" to "Copa da Liga")[path] ?: path.substringAfterLast('.'), Sport.FUTEBOL)

    /** No máximo a cada 3 h (ou quando força). */
    suspend fun carregar(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!force && System.currentTimeMillis() - extrasAt < 3 * 3600_000L) return@withContext
        extrasAt = System.currentTimeMillis()
        val hoje = LocalDate.now(Jogos.zone)
        val ontem = Jogos.today().minusDays(1)
        val paths = TimesFixos.todos.flatMap { it.ligas }.distinct()
        coroutineScope {
            val futuros = paths.map { p -> async { runCatching { Jogos.fetchRange(liga(p), hoje, hoje.plusDays(21)) }.getOrDefault(emptyList()) } }
            val passados = paths.map { p -> async { runCatching { Jogos.fetchRange(liga(p), ontem, ontem) }.getOrDefault(emptyList()) } }
            val f = futuros.awaitAll().flatten()
            val pa = passados.awaitAll().flatten()
            _proximos.value = TimesFixos.todos.mapNotNull { t ->
                f.filter { it.state == GameState.PRE && (TimesFixos.de(it.a.name) === t || TimesFixos.de(it.b.name) === t) }
                    .minByOrNull { it.start }
            }
            _ontem.value = pa.filter { it.state == GameState.POST && it.start.toLocalDate() == ontem && TimesFixos.doJogo(it) != null }
                .sortedBy { it.start }
        }
        val pos = HashMap<String, Posicao>()
        for (t in TimesFixos.todos) {
            val tab = runCatching { tabela(t.tabela) }.getOrNull() ?: continue
            tab.grupos.flatMap { it.linhas }.firstOrNull { TimesFixos.de(it.nome) === t }?.let { pos[t.chave] = Posicao(it.pos, it.pts, t.tabela) }
        }
        _posicoes.value = pos
    }

    /** Tabela de uma liga (guarda 1 h). */
    suspend fun tabela(path: String): Tabela? = withContext(Dispatchers.IO) {
        tabelas[path]?.takeIf { System.currentTimeMillis() - it.at < 3600_000L }?.let { return@withContext it }
        runCatching {
            val json = JSONObject(Jogos.get("https://site.api.espn.com/apis/v2/sports/$path/standings?lang=pt&region=br"))
            val grupos = ArrayList<GrupoTabela>()
            fun stat(e: JSONObject, vararg nomes: String): String {
                val arr = e.optJSONArray("stats") ?: return ""
                for (n in nomes) for (i in 0 until arr.length()) {
                    val st = arr.optJSONObject(i) ?: continue
                    if (st.optString("name") == n || st.optString("type") == n) {
                        return st.optString("displayValue").ifBlank { st.opt("value")?.toString().orEmpty() }
                    }
                }
                return ""
            }
            fun ler(no: JSONObject, nomeGrupo: String) {
                val entries = no.optJSONObject("standings")?.optJSONArray("entries")
                if (entries != null && entries.length() > 0) {
                    val linhas = (0 until entries.length()).mapNotNull { i ->
                        val e = entries.optJSONObject(i) ?: return@mapNotNull null
                        val team = e.optJSONObject("team")
                        val ath = e.optJSONObject("athlete")
                        val cor = e.optJSONObject("note")?.optString("color")?.removePrefix("#")?.toLongOrNull(16)?.let { 0xFF000000 or it }
                        LinhaTabela(
                            pos = stat(e, "rank", "playoffSeed").toDoubleOrNull()?.toInt() ?: (i + 1),
                            nome = team?.optString("displayName").orEmpty().ifBlank { ath?.optString("displayName").orEmpty() },
                            sigla = team?.optString("abbreviation").orEmpty(),
                            logo = team?.optJSONArray("logos")?.optJSONObject(0)?.optString("href")?.ifBlank { null },
                            j = stat(e, "gamesPlayed"), sg = stat(e, "pointDifferential", "differential"),
                            pts = stat(e, "points", "championshipPts", "winPercent"),
                            v = stat(e, "wins"), d = stat(e, "losses"), pct = stat(e, "winPercent"), cor = cor,
                        )
                    }.sortedBy { it.pos }
                    grupos += GrupoTabela(nomeGrupo, linhas)
                }
                no.optJSONArray("children")?.let { ch ->
                    for (i in 0 until ch.length()) ch.optJSONObject(i)?.let { ler(it, it.optString("name").ifBlank { it.optString("abbreviation") }) }
                }
            }
            ler(json, "")
            Tabela(path, grupos, System.currentTimeMillis()).also { tabelas[path] = it }
        }.getOrElse { tabelas[path] }
    }

    /** Detalhes do jogo (futebol e NBA): lances, escalações e estatísticas. */
    suspend fun detalhe(g: Game): Detalhe? = withContext(Dispatchers.IO) {
        val p = g.league.path
        if (!p.startsWith("soccer/") && !p.startsWith("basketball/")) return@withContext null
        runCatching {
            val json = JSONObject(Jogos.get("https://site.api.espn.com/apis/site/v2/sports/$p/summary?lang=pt&region=br&event=${g.id}"))
            val comps = json.optJSONObject("header")?.optJSONArray("competitions")?.optJSONObject(0)?.optJSONArray("competitors")
            var casaId = ""
            if (comps != null) for (i in 0 until comps.length()) {
                val c = comps.optJSONObject(i) ?: continue
                if (c.optString("homeAway") == "home") casaId = c.optString("id")
            }
            val lances = ArrayList<Lance>()
            json.optJSONArray("keyEvents")?.let { ke ->
                for (i in 0 until ke.length()) {
                    val k = ke.optJSONObject(i) ?: continue
                    val tipo = k.optJSONObject("type")?.optString("text").orEmpty()
                    val gol = k.optBoolean("scoringPlay", false)
                    val vermelho = Regex("(?i)red|vermelh|second yellow").containsMatchIn(tipo)
                    val amarelo = !vermelho && Regex("(?i)yellow|amarel").containsMatchIn(tipo)
                    if (!gol && !amarelo && !vermelho) continue
                    val quem = k.optJSONArray("participants")?.let { ps ->
                        (0 until ps.length()).mapNotNull { ps.optJSONObject(it)?.optJSONObject("athlete")?.optString("displayName")?.ifBlank { null } }
                    }?.joinToString(", ").orEmpty()
                    lances += Lance(
                        k.optJSONObject("clock")?.optString("displayValue").orEmpty(), gol, amarelo, vermelho, quem,
                        k.optJSONObject("team")?.optString("id") == casaId,
                    )
                }
            }
            val times = json.optJSONObject("boxscore")?.optJSONArray("teams")
            val est = ArrayList<Estat>()
            if (times != null && times.length() == 2) {
                var t0 = times.getJSONObject(0)
                var t1 = times.getJSONObject(1)
                if (t1.optJSONObject("team")?.optString("id") == casaId) t0 = t1.also { t1 = t0 }
                val s0 = t0.optJSONArray("statistics")
                val s1 = t1.optJSONArray("statistics")
                if (s0 != null && s1 != null) for (i in 0 until s0.length()) {
                    val a = s0.optJSONObject(i) ?: continue
                    val nome = a.optString("name")
                    val b = (0 until s1.length()).mapNotNull { s1.optJSONObject(it) }.firstOrNull { it.optString("name") == nome } ?: continue
                    est += Estat(a.optString("label").ifBlank { nome }, a.optString("displayValue"), b.optString("displayValue"))
                }
            }
            val escal = ArrayList<Escalacao>()
            json.optJSONArray("rosters")?.let { rs ->
                for (i in 0 until rs.length()) {
                    val r = rs.optJSONObject(i) ?: continue
                    val tit = r.optJSONArray("roster")?.let { ro ->
                        (0 until ro.length()).mapNotNull { ro.optJSONObject(it) }.filter { it.optBoolean("starter") }
                            .map { "${it.optString("jersey")} ${it.optJSONObject("athlete")?.optString("displayName").orEmpty()}".trim() }
                    }.orEmpty()
                    val e = Escalacao(r.optJSONObject("team")?.optString("displayName").orEmpty(), r.optString("formation"), tit)
                    if (r.optJSONObject("team")?.optString("id") == casaId) escal.add(0, e) else escal += e
                }
            }
            Detalhe(lances.reversed(), est.take(10), escal)
        }.getOrNull()
    }
}

/** Lembrete 15 min antes de cada jogo seguido (alarme do sistema: chega mesmo com o launcher fechado). */
object Lembretes {
    const val ACT = "br.joao.launcher.LEMBRETE"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("lembretes", Context.MODE_PRIVATE)

    fun agendar(ctx: Context, games: List<Game>, seguidos: Seguidos) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val agora = System.currentTimeMillis()
        val p = prefs(ctx)
        val feitos = p.getStringSet("feitos", emptySet())!!.toMutableSet()
        for (g in games) {
            if (g.state != GameState.PRE) continue
            val quando = g.start.toInstant().toEpochMilli() - 15 * 60_000L
            val segue = seguidos.segue(g)
            val pi = pending(ctx, g)
            if (!segue || quando < agora - 60_000L || g.id in feitos) {
                // deixou de seguir: tira o alarme
                if (!segue) am.cancel(pi)
                continue
            }
            val at = maxOf(quando, agora + 5_000L)
            if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        // lista dos já avisados: limpa todo dia
        if (p.getString("dia", null) != Jogos.today().toString()) p.edit().putString("dia", Jogos.today().toString()).putStringSet("feitos", emptySet()).apply()
        else p.edit().putStringSet("feitos", feitos).apply()
    }

    private fun pending(ctx: Context, g: Game): PendingIntent {
        val nome = if (g.isEvent) "${g.a.name} · ${g.b.name}" else "${g.a.name} × ${g.b.name}"
        val i = Intent(ctx, SpAlertReceiver::class.java).setAction(ACT)
            .putExtra("id", g.id)
            .putExtra("titulo", "Começa em 15 min: $nome")
            .putExtra("texto", listOf(g.time, g.comp, g.channels.take(2).joinToString(" · ")).filter { it.isNotBlank() }.joinToString(" · "))
        return PendingIntent.getBroadcast(ctx, 9000 + (g.id.hashCode() and 0xFFF), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    }

    fun disparou(ctx: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val p = prefs(ctx)
        val feitos = p.getStringSet("feitos", emptySet())!!.toMutableSet()
        if (!feitos.add(id)) return
        p.edit().putStringSet("feitos", feitos).apply()
        SpAlerts.postSeguido(ctx, id + "-lembrete", intent.getStringExtra("titulo").orEmpty(), intent.getStringExtra("texto").orEmpty())
    }
}

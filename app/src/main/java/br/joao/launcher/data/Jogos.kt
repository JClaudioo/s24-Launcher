package br.joao.launcher.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Jogos do dia: placares da API pública da ESPN e canais do Brasil da agenda do Olhar Digital.
 * Só busca quando o launcher está na tela (ou na hora de um jogo do São Paulo, para avisar).
 */

enum class Sport(val label: String, val glyph: String) {
    FUTEBOL("FUTEBOL", "sp_fut"),
    F1("FÓRMULA 1", "sp_f1"),
    NBA("NBA", "sp_bask"),
    NFL("NFL", "sp_nfl"),
    MLB("MLB", "sp_mlb"),
    TENIS("TÊNIS", "sp_tenis"),
    VOLEI("VÔLEI", "sp_volei"),
    PRAIA("VÔLEI DE PRAIA", "sp_praia"),
    MESA("TÊNIS DE MESA", "sp_mesa"),
}

enum class GameState { PRE, LIVE, POST }

data class Side(
    val name: String,
    val abbr: String,
    val logo: String?,
    val score: String,
    val winner: Boolean,
    val classified: Boolean,
)

data class Game(
    val id: String,
    val league: League,
    val comp: String,
    val start: ZonedDateTime,
    val state: GameState,
    /** Ao vivo: "62'", "Intervalo", "4º Q"… */
    val clock: String,
    val a: Side,
    val b: Side,
    /** Mata-mata: "JOGO DE IDA", agregado etc. */
    val note: String,
    val scorers: List<String>,
    /** F1 (sessão) e outros eventos sem dois lados. */
    val isEvent: Boolean = false,
    val channels: List<String> = emptyList(),
    /** F1 encerrada: os 3 primeiros. */
    val podio: List<String> = emptyList(),
) {
    val sport get() = league.sport
    val isSaoPaulo get() = Jogos.isSaoPaulo(a.name) || Jogos.isSaoPaulo(b.name)
    val time: String get() = start.format(DateTimeFormatter.ofPattern("HH:mm"))
}

class League(val path: String, val short: String, val sport: Sport)

data class JogosDay(
    val date: LocalDate,
    val games: List<Game>,
    val at: Long,
    val error: Boolean,
    /** Algumas ligas não responderam (internet ruim). */
    val partial: Boolean = false,
)

object Jogos {
    val zone: ZoneId = ZoneId.of("America/Sao_Paulo")

    val leagues = listOf(
        League("soccer/bra.1", "Brasileirão", Sport.FUTEBOL),
        League("soccer/bra.copa_do_brazil", "Copa do Brasil", Sport.FUTEBOL),
        League("soccer/conmebol.libertadores", "Libertadores", Sport.FUTEBOL),
        League("soccer/conmebol.sudamericana", "Sul-Americana", Sport.FUTEBOL),
        League("soccer/bra.camp.paulista", "Paulistão", Sport.FUTEBOL),
        League("soccer/fifa.friendly", "Amistoso", Sport.FUTEBOL),
        League("soccer/fifa.worldq.conmebol", "Eliminatórias", Sport.FUTEBOL),
        League("soccer/uefa.champions", "Champions League", Sport.FUTEBOL),
        League("soccer/eng.1", "Premier League", Sport.FUTEBOL),
        League("soccer/esp.1", "LaLiga", Sport.FUTEBOL),
        League("soccer/ita.1", "Serie A", Sport.FUTEBOL),
        League("soccer/ger.1", "Bundesliga", Sport.FUTEBOL),
        League("racing/f1", "Fórmula 1", Sport.F1),
        League("basketball/nba", "NBA", Sport.NBA),
        League("football/nfl", "NFL", Sport.NFL),
        League("baseball/mlb", "MLB", Sport.MLB),
        League("tennis/atp", "ATP", Sport.TENIS),
        League("tennis/wta", "WTA", Sport.TENIS),
        // FlashScore (a ESPN não tem): o número é o esporte no FlashScore
        League("flash/12", "Vôlei", Sport.VOLEI),
        League("flash/17", "Vôlei de praia", Sport.PRAIA),
        League("flash/25", "Tênis de mesa", Sport.MESA),
    )
    val soccer get() = leagues.filter { it.sport == Sport.FUTEBOL }

    /** Canais que o João assina: ganham o pontinho vermelho. */
    private val owned = listOf("globo", "sportv", "premiere", "globoplay", "espn", "disney", "max", "prime video", "cazetv", "caze tv", "tnt")
    fun owns(channel: String): Boolean = norm(channel).let { c -> owned.any { c.contains(it) } }

    /** Tenistas brasileiros: aparecem em qualquer rodada. Os outros, só das quartas em diante. */
    private val tennisBr = listOf("fonseca", "haddad", "meligeni", "seyboth", "monteiro")

    /**
     * O que pesquisar no Google ao tocar num jogo: os dois times e a data (assim acha
     * também jogo já encerrado). F1: GP + sessão + ano.
     */
    fun searchQuery(g: Game): String {
        val date = g.start.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        return when {
            g.isEvent -> "${g.a.name} ${g.b.name.substringBefore(":").let { if (g.state == GameState.POST) "" else it }} ${g.start.year}".replace(Regex("\\s+"), " ").trim()
            g.sport == Sport.TENIS -> "${g.a.name} x ${g.b.name} ${g.comp.substringBefore(" · ")} $date"
            else -> "${g.a.name} x ${g.b.name} $date"
        }
    }

    /** O "dia" dos jogos vira às 2h: até lá ainda é ontem. */
    fun today(now: LocalDateTime = LocalDateTime.now(zone)): LocalDate = now.minusHours(2).toLocalDate()

    fun isSaoPaulo(name: String): Boolean = norm(name).let { it == "sao paulo" || it.startsWith("sao paulo ") && !it.contains("paulista") }

    fun norm(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase().replace(Regex("\\s+"), " ").trim()

    // ------------------------------------------------------------------ rede

    fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 12_000
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16) LauncherS24")
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun espnUrl(l: League, date: LocalDate) =
        "https://site.api.espn.com/apis/site/v2/sports/${l.path}/scoreboard?lang=pt&region=br&dates=" +
            date.format(DateTimeFormatter.BASIC_ISO_DATE)

    /** Uma liga num dia. Lança exceção se a rede falhar. */
    fun fetchLeague(l: League, date: LocalDate): List<Game> {
        if (l.path.startsWith("flash/")) return Flash.fetch(l, date)
        val json = JSONObject(get(espnUrl(l, date)))
        val events = json.optJSONArray("events") ?: return emptyList()
        val out = ArrayList<Game>()
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            runCatching {
                when (l.sport) {
                    Sport.F1 -> out += parseF1(l, ev, date)
                    Sport.TENIS -> out += parseTennis(l, ev, date)
                    else -> parseTeams(l, ev)?.let { if (it.start.toLocalDate() == date) out += it }
                }
            }
        }
        return out
    }

    /** Todos os jogos de um intervalo de dias (a ESPN aceita "dates=AAAAMMDD-AAAAMMDD"). Só times. */
    fun fetchRange(l: League, from: LocalDate, to: LocalDate): List<Game> {
        val url = "https://site.api.espn.com/apis/site/v2/sports/${l.path}/scoreboard?lang=pt&region=br&limit=300&dates=" +
            from.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + to.format(DateTimeFormatter.BASIC_ISO_DATE)
        val events = JSONObject(get(url)).optJSONArray("events") ?: return emptyList()
        return (0 until events.length()).mapNotNull { i -> events.optJSONObject(i)?.let { runCatching { parseTeams(l, it) }.getOrNull() } }
    }

    /** O dia inteiro: todas as ligas em paralelo + canais. */
    suspend fun fetchDay(date: LocalDate): JogosDay = withContext(Dispatchers.IO) {
        coroutineScope {
            val results = leagues.map { l -> async { runCatching { fetchLeague(l, date) } } }.awaitAll()
            val channels = async { runCatching { channelPage(date) }.getOrNull() }
            val games = results.flatMap { it.getOrDefault(emptyList()) }
            val failed = results.all { it.isFailure }
            val partial = results.any { it.isFailure }
            val page = channels.await()
            // canais: o FlashScore já manda os do Brasil; os outros vêm da agenda do Olhar Digital
            val withTv = (if (page == null) games else games.map { if (it.channels.isEmpty()) it.copy(channels = findChannels(page, it)) else it })
                // Superliga sem canal: todos os jogos passam no VBTV (streaming da CBV)
                .map { if (it.channels.isEmpty() && it.sport == Sport.VOLEI && it.comp.startsWith("Superliga")) it.copy(channels = listOf("VBTV")) else it }
            JogosDay(date, withTv.sortedBy { it.start }, System.currentTimeMillis(), failed, partial)
        }
    }

    // ------------------------------------------------------------------ ESPN: times (futebol, NBA, NFL, MLB)

    private fun parseTime(s: String): ZonedDateTime {
        val t = runCatching { OffsetDateTime.parse(s).toInstant() }
            .recoverCatching { Instant.parse(s) }
            .getOrElse { OffsetDateTime.parse(s.replace("Z", ":00Z")).toInstant() }
        return t.atZone(zone)
    }

    private fun stateOf(status: JSONObject?): GameState = when (status?.optJSONObject("type")?.optString("state")) {
        "in" -> GameState.LIVE
        "post" -> GameState.POST
        else -> GameState.PRE
    }

    private fun clockOf(sport: Sport, status: JSONObject?): String {
        if (status == null) return ""
        val type = status.optJSONObject("type")
        val name = type?.optString("name").orEmpty()
        val period = status.optInt("period", 0)
        return when {
            name.contains("HALFTIME") -> "Intervalo"
            sport == Sport.FUTEBOL -> status.optString("displayClock").ifBlank { type?.optString("shortDetail").orEmpty() }
            sport == Sport.NBA || sport == Sport.NFL -> if (period > 4) "Prorrog." else if (period > 0) "${period}º Q" else ""
            else -> type?.optString("shortDetail").orEmpty()
        }
    }

    private fun parseTeams(l: League, ev: JSONObject): Game? {
        val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return null
        val competitors = comp.optJSONArray("competitors") ?: return null
        var home: JSONObject? = null
        var away: JSONObject? = null
        for (i in 0 until competitors.length()) {
            val c = competitors.optJSONObject(i) ?: continue
            if (c.optString("homeAway") == "away") away = c else if (home == null) home = c else away = c
        }
        if (home == null || away == null) return null
        val status = ev.optJSONObject("status") ?: comp.optJSONObject("status")
        val state = stateOf(status)
        val start = parseTime(ev.optString("date", comp.optString("date")))

        fun side(c: JSONObject): Side {
            val team = c.optJSONObject("team") ?: JSONObject()
            val name = team.optString("shortDisplayName").ifBlank { team.optString("displayName") }
            val nice = team.optString("displayName").ifBlank { name }
            return Side(
                name = nice,
                abbr = team.optString("abbreviation").ifBlank { nice.take(3).uppercase() },
                logo = team.optString("logo").ifBlank { null },
                score = if (state == GameState.PRE) "" else c.optString("score"),
                winner = state == GameState.POST && c.optBoolean("winner", false),
                classified = state == GameState.POST && c.optBoolean("advance", false),
            )
        }

        // Gols (futebol): "Calleri 41'"
        val scorers = ArrayList<String>()
        comp.optJSONArray("details")?.let { d ->
            for (i in 0 until d.length()) {
                val det = d.optJSONObject(i) ?: continue
                if (!det.optBoolean("scoringPlay", false)) continue
                val who = det.optJSONArray("athletesInvolved")?.optJSONObject(0)
                    ?.let { it.optString("shortName").ifBlank { it.optString("displayName") } }.orEmpty()
                val min = det.optJSONObject("clock")?.optString("displayValue").orEmpty()
                val own = det.optBoolean("ownGoal", false)
                if (who.isNotBlank()) scorers += "$who $min${if (own) " (contra)" else ""}".trim()
            }
        }

        val notes = ArrayList<String>()
        comp.optJSONObject("leg")?.optInt("value", 0)?.let {
            if (it == 1) notes += "JOGO DE IDA" else if (it == 2) notes += "JOGO DE VOLTA"
        }
        comp.optJSONArray("notes")?.let { n ->
            for (i in 0 until n.length()) n.optJSONObject(i)?.optString("headline")?.takeIf { it.isNotBlank() }?.let { notes += it }
        }
        comp.optJSONObject("series")?.optString("summary")?.takeIf { it.isNotBlank() }?.let { notes += it }

        return Game(
            id = ev.optString("id"),
            league = l,
            comp = l.short,
            start = start,
            state = state,
            clock = clockOf(l.sport, status),
            a = side(home),
            b = side(away),
            note = notes.distinct().joinToString(" · "),
            scorers = scorers,
        )
    }

    // ------------------------------------------------------------------ ESPN: F1 (cada sessão é um item)

    private fun f1Session(abbr: String, name: String): String {
        val a = abbr.lowercase()
        return when {
            a.startsWith("fp") -> "Treino livre ${a.drop(2)}"
            a.contains("shootout") || a == "ss" || a == "sq" -> "Classificação sprint"
            a.contains("sprint") || a == "sr" -> "Sprint"
            a.startsWith("qual") || a == "q" -> "Classificação"
            a.startsWith("race") || a == "r" -> "Corrida"
            else -> name.ifBlank { abbr }
        }
    }

    private fun parseF1(l: League, ev: JSONObject, date: LocalDate): List<Game> {
        val title = ev.optString("shortName").ifBlank { ev.optString("name") }
            .replace("Grande Prêmio", "GP").replace("Grand Prix", "GP")
        val sessions = ev.optJSONArray("competitions") ?: return emptyList()
        val out = ArrayList<Game>()
        for (i in 0 until sessions.length()) {
            val s = sessions.optJSONObject(i) ?: continue
            val rawDate = s.optString("date")
            if (rawDate.isBlank()) continue
            val start = parseTime(rawDate)
            if (start.toLocalDate() != date) continue
            val type = s.optJSONObject("type")
            val sub = f1Session(type?.optString("abbreviation").orEmpty(), type?.optString("text").orEmpty())
            val status = s.optJSONObject("status")
            val state = stateOf(status)
            var result = ""
            val podio = ArrayList<Pair<Int, String>>()
            if (state == GameState.POST) {
                s.optJSONArray("competitors")?.let { cs ->
                    for (k in 0 until cs.length()) {
                        val c = cs.optJSONObject(k) ?: continue
                        val ord = c.optInt("order", 0)
                        val a = c.optJSONObject("athlete")
                        val nome = a?.optString("shortName").orEmpty().ifBlank { a?.optString("displayName").orEmpty() }
                        if (ord in 1..3 && nome.isNotBlank()) podio += ord to nome
                    }
                }
                val cs = s.optJSONArray("competitors")
                if (cs != null) for (k in 0 until cs.length()) {
                    val c = cs.optJSONObject(k) ?: continue
                    if (c.optInt("order", 0) == 1 || c.optBoolean("winner", false)) {
                        val who = c.optJSONObject("athlete")?.optString("displayName").orEmpty()
                        if (who.isNotBlank()) result = (if (sub.startsWith("Classif")) "Pole: " else "Vencedor: ") + who
                        break
                    }
                }
            }
            out += Game(
                id = ev.optString("id") + "-" + i,
                league = l,
                comp = "Fórmula 1",
                start = start,
                state = state,
                clock = if (state == GameState.LIVE) status?.optJSONObject("type")?.optString("shortDetail").orEmpty() else "",
                a = Side(title, "F1", null, "", false, false),
                b = Side(if (state == GameState.POST && result.isNotBlank()) result else sub, "", null, "", state == GameState.POST, false),
                note = "",
                scorers = emptyList(),
                isEvent = true,
                podio = podio.sortedBy { it.first }.map { it.second },
            )
        }
        return out
    }

    // ------------------------------------------------------------------ ESPN: tênis (só simples; brasileiros sempre, outros das quartas em diante)

    private fun parseTennis(l: League, ev: JSONObject, date: LocalDate): List<Game> {
        val tourney = ev.optString("shortName").ifBlank { ev.optString("name") }
        val out = ArrayList<Game>()
        val groups = ev.optJSONArray("groupings") ?: JSONArray()
        for (g in 0 until groups.length()) {
            val grp = groups.optJSONObject(g) ?: continue
            val gname = grp.optJSONObject("grouping")?.optString("displayName").orEmpty().lowercase()
            if (gname.contains("doubl") || gname.contains("dupla")) continue
            val comps = grp.optJSONArray("competitions") ?: continue
            for (i in 0 until comps.length()) {
                val c = comps.optJSONObject(i) ?: continue
                val start = runCatching { parseTime(c.optString("date")) }.getOrNull() ?: continue
                if (start.toLocalDate() != date) continue
                val round = c.optJSONObject("round")?.optString("displayName").orEmpty()
                val cs = c.optJSONArray("competitors") ?: continue
                if (cs.length() < 2) continue
                val state = stateOf(c.optJSONObject("status"))
                fun side(o: JSONObject): Side {
                    val name = o.optJSONObject("athlete")?.optString("displayName").orEmpty()
                    val sets = o.optJSONArray("linescores")
                    val score = if (sets == null || state == GameState.PRE) "" else
                        (0 until sets.length()).mapNotNull { sets.optJSONObject(it)?.optInt("value") }.joinToString(" ")
                    return Side(name, name.take(3).uppercase(), null, score, state == GameState.POST && o.optBoolean("winner"), false)
                }
                val a = side(cs.getJSONObject(0))
                val b = side(cs.getJSONObject(1))
                val r = norm(round)
                val late = listOf("quart", "semi", "final").any { r.contains(it) }
                val br = tennisBr.any { norm(a.name).contains(it) || norm(b.name).contains(it) }
                if (!late && !br) continue
                out += Game(
                    id = c.optString("id"),
                    league = l,
                    comp = listOf(tourney, round).filter { it.isNotBlank() }.joinToString(" · "),
                    start = start,
                    state = state,
                    clock = if (state == GameState.LIVE) c.optJSONObject("status")?.optJSONObject("type")?.optString("shortDetail").orEmpty() else "",
                    a = a, b = b, note = "", scorers = emptyList(),
                )
            }
        }
        return out
    }

    // ------------------------------------------------------------------ canais (Olhar Digital)

    private fun channelPage(date: LocalDate): String {
        val html = get("https://olhardigital.com.br/esportes/jogos/" + date.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")) + "/")
        val text = html
            .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?i)<br\\s*/?>|</(p|div|li|h[1-6]|tr|section|article)>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&#8211;", "–").replace("&#8212;", "—")
            .replace(Regex("&#\\d+;"), " ")
        return norm(text.replace("\n", " ¶ ")).replace(" ¶ ", "\n").replace("¶", "\n")
    }

    private fun keyOf(name: String): String {
        val n = norm(name).replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
        // "Manchester United" → "manchester united"; "Atlético-MG" → "atletico"
        return n.split(" ").filter { it.length >= 3 }.take(2).joinToString(" ").ifBlank { n }
    }

    private val known = listOf(
        "Globoplay", "Globo", "SporTV 2", "SporTV 3", "SporTV", "Premiere", "ESPN 2", "ESPN 3", "ESPN 4", "ESPN", "Disney+", "Max",
        "HBO Max", "Prime Video", "CazéTV", "TNT Sports", "TNT", "Paramount+", "Record", "Band", "SBT", "YouTube", "Nosso Futebol",
        "GOAT", "DAZN", "Zapping", "VBTV", "Canal GOAT", "NBA League Pass", "F1 TV", "Sportynet", "UFC Fight Pass", "Xsports",
    )

    private fun prettyChannel(raw: String): String? {
        val c = raw.trim().trim('.', ';', ':', '-', '–', '—').trim()
        if (c.isBlank() || c.length > 28) return null
        known.firstOrNull { norm(it) == c }?.let { return it }
        known.firstOrNull { c.startsWith(norm(it)) }?.let { return it }
        return c.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }

    private fun splitChannels(s: String): List<String> =
        s.split(Regex(",|/|\\se\\s|\\|")).mapNotNull { prettyChannel(it) }.distinct().take(5)

    fun findChannels(page: String, g: Game): List<String> {
        return runCatching {
        val ka = if (g.isEvent) "formula 1" else keyOf(g.a.name)
        val kb = if (g.isEvent) "" else keyOf(g.b.name)
        var from = 0
        while (true) {
            val ia = page.indexOf(ka, from)
            if (ia < 0) return emptyList()
            from = ia + ka.length
            val window = page.substring(ia, minOf(page.length, ia + 700))
            if (kb.isNotEmpty() && !window.substring(0, minOf(window.length, 160)).contains(kb)) continue
            // agenda: "... Onde assistir: Globo e Premiere"
            val oa = window.indexOf("onde assistir")
            if (oa >= 0) {
                val rest = window.substring(oa + "onde assistir".length).trimStart(':', ' ', '\n')
                val line = rest.substringBefore("\n")
                return splitChannels(line)
            }
            // matéria do dia: "Time A x Time B — 19h — Globo e Premiere"
            val line = window.substringBefore("\n")
            val dash = maxOf(line.lastIndexOf("—"), line.lastIndexOf("–"))
            if (dash >= 0) return splitChannels(line.substring(dash + 1))
        }
        emptyList<String>()
        }.getOrDefault(emptyList())
    }
}

/** Guarda o dia carregado e busca de novo só quando precisa. */
class JogosRepository(private val online: () -> Boolean = { true }) {
    private val _state = MutableStateFlow<JogosDay?>(null)
    val state: StateFlow<JogosDay?> = _state
    private val cache = HashMap<LocalDate, JogosDay>()
    private var loading = false
    /** Chamado a cada carga dos jogos de hoje (o launcher usa para marcar os avisos do São Paulo). */
    var onToday: ((JogosDay) -> Unit)? = null

    fun cached(date: LocalDate): JogosDay? = cache[date]

    /** Busca de novo se passou do tempo: 45 s com jogo ao vivo, 10 min sem. */
    fun isStale(date: LocalDate): Boolean {
        val d = cache[date] ?: return true
        val live = d.games.any { it.state == GameState.LIVE } ||
            d.games.any { it.state == GameState.PRE && it.start.isBefore(ZonedDateTime.now(Jogos.zone).plusMinutes(2)) }
        val age = System.currentTimeMillis() - d.at
        return age > (if (live) 45_000L else 10 * 60_000L) || d.error
    }

    /** A ilha atualiza só as ligas dos jogos seguidos: troca esses jogos na lista do dia. */
    fun patch(date: LocalDate, fresh: List<Game>) {
        val d = cache[date] ?: return
        if (fresh.isEmpty()) return
        val byId = fresh.associateBy { it.id }
        val novo = d.copy(games = d.games.map { g -> byId[g.id]?.let { f -> f.copy(channels = f.channels.ifEmpty { g.channels }) } ?: g })
        cache[date] = novo
        if (date == Jogos.today()) _state.value = novo
    }

    suspend fun load(date: LocalDate, force: Boolean = false): JogosDay? {
        if (!force && !isStale(date)) return cache[date].also { if (date == Jogos.today()) _state.value = it }
        if (loading) return cache[date]
        val old = cache[date]
        // sem internet: nem tenta; mantém o que já tinha e avisa
        if (!online()) {
            val off = old?.copy(error = true) ?: JogosDay(date, emptyList(), 0L, error = true)
            cache[date] = off
            if (date == Jogos.today()) _state.value = off
            return off
        }
        loading = true
        try {
            val day = Jogos.fetchDay(date)
            // rede caiu (toda ou parte): mantém o que já tinha
            val keep = when {
                old == null || old.games.isEmpty() -> day
                day.error -> old.copy(error = true)
                day.partial && day.games.size < old.games.size -> old.copy(error = true)
                else -> day
            }
            cache[date] = keep
            if (date == Jogos.today()) {
                _state.value = keep
                if (!day.error) onToday?.invoke(keep)
            }
            return keep
        } finally {
            loading = false
        }
    }
}

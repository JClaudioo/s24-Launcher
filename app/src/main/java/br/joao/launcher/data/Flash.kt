package br.joao.launcher.data

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Vôlei, vôlei de praia e tênis de mesa pelo FlashScore (os dados por trás do site, sem propaganda).
 * Formato: registros separados por "~", campos "CHAVE÷valor" separados por "¬".
 *  ZA = competição · AA = id · AD = início (unix) · AB = 1 a começar, 2 ao vivo, 3 encerrado
 *  AE/AF = mandante/visitante · AG/AH = sets ganhos · AS = vencedor (1/2)
 *  BA,BC,BE… = pontos do mandante em cada set · BB,BD,BF… = do visitante
 *  OA/OB = escudo · FU/FV = país (tênis de mesa) · AL = JSON com os canais ("1")
 */
object Flash {
    private const val HOST = "https://local-global.flashscore.ninja/2/x/feed/"
    private const val IMG = "https://static.flashscore.com/res/image/data/"

    fun fetch(l: League, date: LocalDate): List<Game> {
        val sport = l.path.substringAfter("flash/")
        val offset = ChronoUnit.DAYS.between(LocalDate.now(Jogos.zone), date)
        val body = getFeed("${HOST}f_${sport}_${offset}_-3_pt_1")
        return parse(l, body, date)
    }

    private fun getFeed(url: String): String {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16)")
        conn.setRequestProperty("x-fsign", "SW9D1eZo")
        conn.setRequestProperty("Referer", "https://www.flashscore.com.br/")
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun fields(rec: String): Map<String, String> {
        val m = HashMap<String, String>()
        for (f in rec.split('¬')) {
            val i = f.indexOf('÷')
            if (i > 0) m[f.substring(0, i)] = f.substring(i + 1)
        }
        return m
    }

    /** "BRAZIL: Superliga Women" → "Superliga Feminina" etc. */
    private fun compName(za: String): String {
        val country = za.substringBefore(":").trim()
        var name = za.substringAfter(":").trim()
        val women = name.endsWith(" Women")
        name = name.removeSuffix(" Women").trim()
        if (country == "BRAZIL" && name.contains("Superliga", ignoreCase = true)) {
            val fase = name.substringAfter(" - ", "").trim()
            val base = if (women || za.contains("Women", ignoreCase = true)) "Superliga Feminina" else "Superliga Masculina"
            return if (fase.isNotBlank()) "$base · $fase" else base
        }
        name = name.replace("Nations League", "Liga das Nações").replace("World Championship", "Mundial")
            .replace("Olympic Games", "Olimpíadas")
        return if (women) "$name · Feminino" else name
    }

    /** Quais competições entram (o FlashScore traz o mundo inteiro). */
    private fun wanted(sport: Sport, za: String, homeCountry: String?, awayCountry: String?, home: String, away: String): Boolean {
        val z = Jogos.norm(za)
        return when (sport) {
            Sport.VOLEI -> z.startsWith("brazil:") ||
                listOf("nations league", "world championship", "olympic", "club world", "south america", "world cup").any { z.contains(it) } ||
                (z.startsWith("world:") || z.startsWith("south america:"))
            Sport.PRAIA -> true
            Sport.MESA -> homeCountry == "Brazil" || awayCountry == "Brazil" ||
                listOf("world championship", "olympic", "finals", "pan american").any { z.contains(it) }
            else -> false
        }
    }

    private fun cleanTeam(n: String) = n.removeSuffix(" W").trim()

    private fun channels(al: String?): List<String> {
        if (al.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(al).optJSONArray("1") ?: return emptyList()
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("BN") }
                .filter { it.contains("(Bra)") }
                .map { it.replace("(Bra)", "").trim() }
                .distinct()
        }.getOrDefault(emptyList())
    }

    fun parse(l: League, body: String, date: LocalDate): List<Game> {
        val out = ArrayList<Game>()
        var za = ""
        for (rec in body.split('~')) {
            if (rec.startsWith("ZA÷")) {
                za = fields(rec)["ZA"].orEmpty()
                continue
            }
            if (!rec.startsWith("AA÷")) continue
            runCatching {
                val f = fields(rec)
                val start = Instant.ofEpochSecond(f["AD"]!!.toLong()).atZone(Jogos.zone)
                if (start.toLocalDate() != date) return@runCatching
                val home = cleanTeam(f["AE"] ?: f["CX"].orEmpty())
                val away = cleanTeam(f["AF"].orEmpty())
                if (!wanted(l.sport, za, f["FU"], f["FV"], home, away)) return@runCatching
                val state = when (f["AB"]) { "2" -> GameState.LIVE; "3" -> GameState.POST; else -> GameState.PRE }
                val winner = f["AS"]
                // set em andamento = quantos sets já têm pontos
                val setKeys = listOf("BA", "BC", "BE", "BG", "BI", "BK", "BM")
                val setNow = setKeys.count { f[it] != null }
                val unit = if (l.sport == Sport.MESA) "game" else "set"
                val parts = listOf(home, away)
                fun side(i: Int): Side {
                    val name = parts[i]
                    val logo = f[if (i == 0) "OA" else "OB"]?.takeIf { it.isNotBlank() }?.let { IMG + it }
                    val abbr = f[if (i == 0) "WM" else "WN"].orEmpty().ifBlank { name.take(3).uppercase() }
                    val score = if (state == GameState.PRE) "" else f[if (i == 0) "AG" else "AH"].orEmpty()
                    return Side(name, abbr, logo, score, state == GameState.POST && winner == (i + 1).toString(), false)
                }
                out += Game(
                    id = "fs-" + f["AA"],
                    league = l,
                    comp = compName(za),
                    start = start,
                    state = state,
                    clock = if (state == GameState.LIVE && setNow > 0) "${setNow}º $unit" else "",
                    a = side(0),
                    b = side(1),
                    note = "",
                    scorers = emptyList(),
                    channels = channels(f["AL"]),
                )
            }
        }
        return out
    }
}

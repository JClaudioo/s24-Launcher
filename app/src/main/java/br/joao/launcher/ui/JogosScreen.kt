package br.joao.launcher.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.joao.launcher.data.Game
import br.joao.launcher.data.GameState
import br.joao.launcher.data.Jogos
import br.joao.launcher.data.JogosDay
import br.joao.launcher.data.JogosRepository
import br.joao.launcher.data.Side
import br.joao.launcher.data.Sport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val ptBR = Locale("pt", "BR")
private val Faint = Color(0x73F4F6F8)
private val CardBg = Color(0x0BF4F6F8)
private val CardLine = Color(0x17F4F6F8)

// ------------------------------------------------------------------ escudos (cache na memória e no disco)

private object Logos {
    val mem = LruCache<String, ImageBitmap>(120)

    fun load(ctx: Context, url: String): ImageBitmap? = runCatching {
        val dir = File(ctx.cacheDir, "escudos").apply { mkdirs() }
        val f = File(dir, Integer.toHexString(url.hashCode()) + ".png")
        if (!f.exists()) {
            val bytes = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).run {
                connectTimeout = 8000; readTimeout = 8000
                try { inputStream.use { it.readBytes() } } finally { disconnect() }
            }
            f.writeBytes(bytes)
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        BitmapFactory.decodeFile(f.path, opts)?.asImageBitmap()
    }.getOrNull()?.also { mem.put(url, it) }
}

@Composable
fun Escudo(url: String?, abbr: String, size: Dp, dim: Boolean = false) {
    val ctx = LocalContext.current
    // A imagem é presa ao endereço do escudo: se o cartão for reaproveitado para outro jogo,
    // começa do zero (antes ficava o escudo do jogo anterior).
    var img by remember(url) { mutableStateOf(url?.let { Logos.mem.get(it) }) }
    LaunchedEffect(url) {
        if (url != null && img == null) img = withContext(Dispatchers.IO) { Logos.load(ctx.applicationContext, url) }
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(if (dim) 0x14F4F6F8 else 0x24F4F6F8)),
        contentAlignment = Alignment.Center,
    ) {
        val i = img
        if (i != null) {
            Image(i, null, Modifier.size(size * 0.74f), alpha = if (dim) 0.5f else 1f)
        } else {
            Txt(abbr.take(3), (size.value * 0.28f).sp, weight = FontWeight.Bold, color = if (dim) Faint else Palette.Ink)
        }
    }
}

// ------------------------------------------------------------------ card da tela inicial

@Composable
fun JogosCard(day: JogosDay?, onOpen: () -> Unit) {
    val sp = day?.games?.firstOrNull { it.isSaoPaulo }
    val live = day?.games?.count { it.state == GameState.LIVE } ?: 0
    val total = day?.games?.size ?: 0
    val liveSp = sp?.state == GameState.LIVE
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (liveSp) Brush.verticalGradient(listOf(Color(0x2EE0352C), Color(0xD90A0A0C))) else Brush.verticalGradient(listOf(Color(0xC70A0A0C), Color(0xC70A0A0C))))
            .border(if (liveSp) 1.5.dp else 1.dp, if (liveSp) Palette.Red.copy(alpha = 0.6f) else Color(0x24F4F6F8), shape)
            .tap("Abrir Jogos", onOpen)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (sp != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (liveSp) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Palette.Red))
                } else {
                    Glyph("star", 13.dp)
                }
                Spacer(Modifier.width(8.dp))
                Escudo(sp.a.logo, sp.a.abbr, 22.dp)
                Spacer(Modifier.width(6.dp))
                val mid = if (sp.state == GameState.PRE) " × " else " ${sp.a.score.ifBlank { "0" }} – ${sp.b.score.ifBlank { "0" }} "
                Txt("${short(sp.a.name)}$mid${short(sp.b.name)}", 13.5.sp, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(6.dp))
                Escudo(sp.b.logo, sp.b.abbr, 22.dp)
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                when (sp.state) {
                    GameState.PRE -> Txt(sp.time, 14.sp, family = Fonts.Display, weight = FontWeight.Black)
                    GameState.LIVE -> Txt(sp.clock.ifBlank { "AO VIVO" }, 13.sp, weight = FontWeight.Bold, color = Palette.Red)
                    GameState.POST -> Txt(resultadoSp(sp), 12.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.height(7.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph("ball", 15.dp, tint = Palette.InkSoft)
            Spacer(Modifier.width(8.dp))
            when {
                day == null -> Txt("Jogos de hoje · carregando…", 11.5.sp, color = Palette.InkSoft)
                total == 0 -> Txt("Nenhum jogo hoje dos seus campeonatos", 11.5.sp, color = Palette.InkSoft)
                else -> {
                    Txt("Hoje: $total jogo${if (total > 1) "s" else ""}", 11.5.sp, color = Palette.InkSoft)
                    if (live > 0) {
                        Txt(" · ", 11.5.sp, color = Palette.InkSoft)
                        Txt("$live ao vivo", 11.5.sp, weight = FontWeight.Bold, color = Palette.Red)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            val tv = if (sp != null && sp.state != GameState.POST) sp.channels.take(2).joinToString(" · ") else ""
            Txt(if (tv.isNotBlank()) "$tv ›" else "›", 11.5.sp, color = Palette.InkSoft, maxLines = 1)
        }
    }
}

private fun short(name: String) = name.replace("Futebol Clube", "").replace(" FC", "").trim()

private fun resultadoSp(g: Game): String {
    val sp = if (Jogos.isSaoPaulo(g.a.name)) g.a else g.b
    val opp = if (sp === g.a) g.b else g.a
    val s = sp.score.toIntOrNull() ?: 0
    val o = opp.score.toIntOrNull() ?: 0
    return when {
        s > o -> "FIM · VITÓRIA"
        s < o -> "FIM · DERROTA"
        else -> "FIM · EMPATE"
    }
}

// ------------------------------------------------------------------ tela Jogos

@Composable
fun JogosSheet(
    repo: JogosRepository,
    seguidos: br.joao.launcher.data.Seguidos,
    extras: br.joao.launcher.data.ExtrasRepository,
    close: () -> Unit,
    openGame: (Game) -> Unit,
) {
    // Navegação dentro da tela Jogos: lista · tabela · detalhes do jogo (voltar do celular volta um passo)
    var tabela by remember { mutableStateOf<String?>(null) }
    var detalhe by remember { mutableStateOf<Game?>(null) }
    androidx.activity.compose.BackHandler(enabled = detalhe != null || tabela != null) {
        if (detalhe != null) detalhe = null else tabela = null
    }
    // Futebol e NBA abrem os detalhes; os outros esportes, o Google
    val abrir: (Game) -> Unit = { g ->
        if (g.league.path.startsWith("soccer/") || g.league.path.startsWith("basketball/")) detalhe = g else openGame(g)
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalSeguidos provides seguidos) {
        when {
            detalhe != null -> DetalheScreen(extras, repo, detalhe!!, voltar = { detalhe = null }, google = openGame)
            tabela != null -> TabelaScreen(extras, tabela!!, voltar = { tabela = null }, trocar = { tabela = it })
            else -> JogosSheetConteudo(repo, extras, close, abrir, abrirTabela = { tabela = it })
        }
    }
}

/** Sininho dos jogos (seguir = avisos e placar na ilha da câmera). */
val LocalSeguidos = androidx.compose.runtime.staticCompositionLocalOf<br.joao.launcher.data.Seguidos?> { null }

@Composable
internal fun Sino(g: Game) {
    val seg = LocalSeguidos.current ?: return
    val ids by seg.ids.collectAsState()
    val on = ids.let { seg.segue(g) }
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(if (on) Palette.Red.copy(alpha = 0.18f) else Color.Transparent)
            .tap(if (on) "Parar de seguir este jogo" else "Seguir este jogo") { seg.alternar(g) },
        contentAlignment = Alignment.Center,
    ) { Glyph(if (on) "sino_on" else "sino", 17.dp, tint = if (on) Palette.Red else Faint) }
}

@Composable
private fun JogosSheetConteudo(
    repo: JogosRepository,
    extras: br.joao.launcher.data.ExtrasRepository,
    close: () -> Unit,
    openGame: (Game) -> Unit,
    abrirTabela: (String) -> Unit,
) {
    LaunchedEffect(Unit) { runCatching { extras.carregar() } }
    val proximos by extras.proximos.collectAsState()
    val ontem by extras.ontem.collectAsState()
    val posicoes by extras.posicoes.collectAsState()
    var day by remember { mutableStateOf(Jogos.today()) }
    var data by remember { mutableStateOf(repo.cached(day)) }
    LaunchedEffect(day) {
        data = repo.cached(day)
        while (true) {
            data = repo.load(day) ?: data
            val live = data?.games?.any { it.state == GameState.LIVE } == true
            delay(if (live) 45_000L else 5 * 60_000L)
        }
    }
    val today = Jogos.today()
    val allGames = data?.games.orEmpty()
    val liveTotal = allGames.count { it.state == GameState.LIVE }
    // "Ao vivo": vale junto com o esporte escolhido; sem jogo rolando, desliga sozinho
    var soVivo by remember { mutableStateOf(false) }
    val vivoOn = soVivo && liveTotal > 0
    val games = if (vivoOn) allGames.filter { it.state == GameState.LIVE } else allGames
    val sp = games.firstOrNull { it.isSaoPaulo }
    val others = games.filter { it !== sp }
    val allSections = Sport.entries.mapNotNull { s -> others.filter { it.sport == s }.takeIf { it.isNotEmpty() }?.let { s to it } }
    val live = games.count { it.state == GameState.LIVE }
    // Filtro por esporte (null = Todos); se o esporte escolhido não tem jogo no dia, volta para Todos
    var filtro by remember { mutableStateOf<Sport?>(null) }
    val present = Sport.entries.filter { s -> games.any { it.sport == s } }
    val f = filtro?.takeIf { it in present }
    val sections = if (f == null) allSections else allSections.filter { it.first == f }
    val showSp = sp != null && (f == null || f == Sport.FUTEBOL)

    Box(Modifier.fillMaxSize().background(Color(0xFF050506))) {
        LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars),
        ) {
            item {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).padding(end = 4.dp).tap("Voltar", close), contentAlignment = Alignment.CenterStart) {
                            Glyph("back", 24.dp)
                        }
                        Column(Modifier.weight(1f)) {
                            Txt("Jogos", 30.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, lineHeight = 32.sp)
                            Txt(
                                day.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", ptBR)).replaceFirstChar { it.titlecase(ptBR) },
                                12.5.sp, color = Palette.InkSoft,
                            )
                        }
                        Box(Modifier.size(7.dp).clip(CircleShape).background(if (live > 0) Palette.Red else Faint))
                        Spacer(Modifier.width(6.dp))
                        Txt(
                            when {
                                data == null -> "carregando"
                                live > 0 -> "$live ao vivo"
                                else -> "${games.size} jogo${if (games.size == 1) "" else "s"}"
                            },
                            11.5.sp, weight = FontWeight.Bold, color = Palette.InkSoft,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in 0..4) {
                            val d = today.plusDays(i.toLong())
                            DayPill(d, i == 0, d == day, Modifier.weight(1f)) { day = d }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x0FF4F6F8))
                            .tap("Abrir a tabela") { abrirTabela(br.joao.launcher.data.TABELAS.first().first) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph("grid", 15.dp)
                        Spacer(Modifier.width(7.dp))
                        Txt("Tabelas", 12.5.sp, weight = FontWeight.Bold)
                    }
                    if (present.size > 1 || liveTotal > 0) {
                        Spacer(Modifier.height(14.dp))
                        SportChips(games, present, f, liveTotal, vivoOn, { soVivo = !soVivo }) { filtro = it }
                    }
                    if (data?.error == true) {
                        Spacer(Modifier.height(12.dp))
                        Txt(
                            if (games.isEmpty()) "Sem conexão. Os jogos aparecem quando a internet voltar."
                            else "Sem conexão: mostrando o que já tinha carregado.",
                            12.sp, color = Palette.InkMuted,
                        )
                    }
                }
            }
            if (showSp && sp != null) item { Spacer(Modifier.height(18.dp)); PrioCard(sp, openGame) }
            // Próximo jogo (e posição) dos times fixos que não jogam neste dia
            if (day == today && !vivoOn && (f == null || f == Sport.FUTEBOL)) {
                val semJogo = br.joao.launcher.data.TimesFixos.todos.filter { t ->
                    allGames.none { br.joao.launcher.data.TimesFixos.de(it.a.name) === t || br.joao.launcher.data.TimesFixos.de(it.b.name) === t }
                }
                items(semJogo, key = { "prox-" + it.chave }) { t ->
                    val pj = proximos.firstOrNull { br.joao.launcher.data.TimesFixos.de(it.a.name) === t || br.joao.launcher.data.TimesFixos.de(it.b.name) === t }
                    val pos = posicoes[t.chave]
                    if (pj != null || pos != null) {
                        Spacer(Modifier.height(14.dp))
                        ProximoCard(t, pj, pos, abrirTabela)
                    }
                }
                // Resumo de ontem: até o meio-dia
                if (java.time.LocalTime.now(Jogos.zone).hour < 12 && ontem.isNotEmpty()) item {
                    Spacer(Modifier.height(14.dp))
                    OntemCard(ontem, openGame)
                }
            }
            items(sections, key = { it.first.name }) { (sport, list) ->
                Section(sport, list, openGame)
            }
            if (data != null && data?.error != true && games.isEmpty()) item {
                Txt(
                    if (vivoOn) "Nenhum jogo ao vivo agora." else "Nenhum jogo dos seus campeonatos neste dia.", 14.sp, color = Palette.InkSoft,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 30.dp),
                )
            }
            item { Legend() }
        }
    }
}

private val chipName = mapOf(
    Sport.FUTEBOL to "Futebol", Sport.F1 to "Fórmula 1", Sport.NBA to "Basquete", Sport.NFL to "NFL", Sport.MLB to "MLB",
    Sport.TENIS to "Tênis", Sport.VOLEI to "Vôlei", Sport.PRAIA to "Vôlei de praia", Sport.MESA to "Tênis de mesa",
)

/** Chips do filtro: Todos + cada esporte com jogo no dia (desliza para o lado). */
@Composable
private fun SportChips(
    games: List<Game>, present: List<Sport>, selected: Sport?,
    liveTotal: Int, aoVivo: Boolean, toggleVivo: () -> Unit, pick: (Sport?) -> Unit,
) {
    androidx.compose.foundation.lazy.LazyRow(
        Modifier.padding(start = 0.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (liveTotal > 0) {
            item {
                // "Ao vivo" (ponto vermelho): mostra só o que está rolando, em Todos ou no esporte escolhido
                val shape = RoundedCornerShape(20.dp)
                Row(
                    Modifier.height(40.dp).clip(shape)
                        .background(if (aoVivo) Palette.Red else Color(0x0DF4F6F8))
                        .border(1.dp, if (aoVivo) Palette.Red else Palette.Red.copy(alpha = 0.5f), shape)
                        .tap("Só ao vivo", toggleVivo).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (aoVivo) Color(0xFF0B0C0E) else Palette.Red))
                    Spacer(Modifier.width(7.dp))
                    Txt("Ao vivo", 13.sp, weight = FontWeight.Bold, color = if (aoVivo) Color(0xFF0B0C0E) else Palette.Ink)
                    Spacer(Modifier.width(6.dp))
                    Txt(liveTotal.toString(), 11.sp, weight = FontWeight.ExtraBold, color = if (aoVivo) Color(0x8C0B0C0E) else Palette.Red)
                }
            }
            item { Box(Modifier.width(1.dp).height(20.dp).background(Color(0x2EF4F6F8))) }
        }
        item {
            SportChip("all", "Todos", games.size, games.any { it.state == GameState.LIVE }, selected == null) { pick(null) }
        }
        items(present, key = { it.name }) { s ->
            val list = games.filter { it.sport == s }
            SportChip(s.glyph, chipName[s] ?: s.label, list.size, list.any { it.state == GameState.LIVE }, selected == s) { pick(s) }
        }
    }
}

@Composable
private fun SportChip(glyph: String, name: String, count: Int, live: Boolean, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .height(40.dp)
            .clip(shape)
            .background(if (on) Palette.Ink else Color(0x0DF4F6F8))
            .border(1.dp, if (on) Palette.Ink else Color(0x24F4F6F8), shape)
            .tap(name, onClick)
            .padding(start = 7.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(if (on) Color(0xFF0B0C0E) else Color(0xE60A0A0C)),
            contentAlignment = Alignment.Center,
        ) { Glyph(glyph, 16.dp) }
        Spacer(Modifier.width(7.dp))
        Txt(name, 13.sp, weight = FontWeight.Bold, color = if (on) Color(0xFF0B0C0E) else Palette.Ink, maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Txt(
            count.toString(), 11.sp, weight = FontWeight.ExtraBold,
            color = when {
                live -> Palette.Red
                on -> Color(0x8C0B0C0E)
                else -> Faint
            },
        )
    }
}

@Composable
private fun DayPill(d: LocalDate, isToday: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .height(54.dp)
            .clip(shape)
            .background(if (selected) Palette.Ink else Color(0x0DF4F6F8))
            .border(1.dp, if (selected) Palette.Ink else Color(0x1AF4F6F8), shape)
            .tap(if (isToday) "Hoje" else d.toString(), onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val ink = if (selected) Color(0xFF0B0C0E) else Palette.Ink
        Txt(
            if (isToday) "HOJE" else d.dayOfWeek.getDisplayName(TextStyle.SHORT, ptBR).replace(".", "").uppercase(ptBR).take(3),
            10.5.sp, weight = FontWeight.Bold, color = ink, letterSpacing = 0.8.sp,
        )
        Txt(d.dayOfMonth.toString(), 17.sp, family = Fonts.Display, weight = FontWeight.Black, color = ink, lineHeight = 18.sp)
    }
}

@Composable
private fun PrioCard(g: Game, openGame: (Game) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val liveNow = g.state == GameState.LIVE
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0x29E0352C), Color(0x0FE0352C))))
            .border(1.5.dp, Palette.Red.copy(alpha = 0.55f), shape)
            .tap("Ver no Google") { openGame(g) }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph("star", 14.dp)
            Spacer(Modifier.width(7.dp))
            Txt("SEU TIME · ${g.comp.uppercase(ptBR)}", 12.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp, maxLines = 1,
                modifier = Modifier.weight(1f))
            Sino(g)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrioSide(g.a, g)
                PrioSide(g.b, g)
            }
            Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(64.dp).background(Color(0x26F4F6F8)))
            Column(Modifier.width(70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val (t1, t2) = when (g.state) {
                    GameState.PRE -> g.time to "hoje"
                    GameState.LIVE -> g.clock.ifBlank { "—" } to "AO VIVO"
                    GameState.POST -> "FIM" to g.time
                }
                Txt(t1, 20.sp, family = Fonts.Display, weight = FontWeight.Black, color = if (liveNow) Palette.Red else Palette.Ink, maxLines = 1)
                Txt(t2, 11.sp, weight = FontWeight.Bold, color = Palette.InkSoft)
            }
        }
        val spSide = if (Jogos.isSaoPaulo(g.a.name)) g.a else g.b
        val goals = g.scorers.takeIf { it.isNotEmpty() }?.joinToString(", ")
        val extra = listOfNotNull(goals?.let { "Gols: $it" }, g.note.takeIf { it.isNotBlank() }).joinToString(" · ")
        if (extra.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Txt(extra, 12.sp, color = Palette.InkSoft, maxLines = 3)
        }
        if (g.state == GameState.POST && spSide.classified) {
            Spacer(Modifier.height(8.dp))
            Tag("SÃO PAULO CLASSIFICADO", solid = true)
        }
        if (g.state != GameState.POST && g.channels.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Channels(g.channels)
        }
    }
}

@Composable
private fun PrioSide(s: Side, g: Game) {
    val style = sideStyle(s, g, prio = true)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Escudo(s.logo, s.abbr, 30.dp, dim = style.dim)
        Spacer(Modifier.width(10.dp))
        Txt(s.name, 17.sp, weight = style.weight, color = style.color, maxLines = 1, modifier = Modifier.weight(1f))
        Txt(s.score, 22.sp, family = Fonts.Display, weight = FontWeight.Black, color = style.color)
    }
}

private class SideStyle(val weight: FontWeight, val color: Color, val dim: Boolean)

private fun sideStyle(s: Side, g: Game, prio: Boolean = false): SideStyle {
    val anyWinner = g.a.winner || g.b.winner
    return when {
        g.state == GameState.POST && anyWinner && s.winner -> SideStyle(FontWeight.ExtraBold, Palette.Ink, false)
        g.state == GameState.POST && anyWinner -> SideStyle(FontWeight.SemiBold, Faint, true)
        prio && g.state == GameState.LIVE && !Jogos.isSaoPaulo(s.name) -> SideStyle(FontWeight.SemiBold, Palette.InkSoft, false)
        prio && Jogos.isSaoPaulo(s.name) -> SideStyle(FontWeight.ExtraBold, Palette.Ink, false)
        else -> SideStyle(FontWeight.Bold, Palette.Ink, false)
    }
}

@Composable
private fun Section(sport: Sport, list: List<Game>, openGame: (Game) -> Unit) {
    val live = list.count { it.state == GameState.LIVE }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pastilha(34.dp) { Glyph(sport.glyph, 19.dp) }
            Spacer(Modifier.width(10.dp))
            Txt(sport.label, 14.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
            Txt(
                if (live > 0) "${list.size} · $live ao vivo" else "${list.size} jogo${if (list.size > 1) "s" else ""}",
                11.5.sp, weight = FontWeight.Bold, color = Faint,
            )
        }
        list.forEach { g ->
            // cada cartão preso ao seu jogo (não troca de jogo quando a lista muda)
            androidx.compose.runtime.key(g.id) {
                Spacer(Modifier.height(10.dp))
                GameCard(g, openGame)
            }
        }
    }
}

@Composable
private fun GameCard(g: Game, openGame: (Game) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val liveNow = g.state == GameState.LIVE
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CardBg)
            .border(1.dp, if (liveNow) Palette.Red.copy(alpha = 0.45f) else CardLine, shape)
            .tap("Ver no Google") { openGame(g) },
    ) {
        if (liveNow) {
            Box(Modifier.padding(top = 14.dp, bottom = 14.dp).width(3.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Red))
        }
        Column(Modifier.padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(54.dp)) {
                    when (g.state) {
                        GameState.PRE -> Txt(g.time, 15.sp, family = Fonts.Display, weight = FontWeight.Black)
                        GameState.LIVE -> {
                            Txt("AO VIVO", 12.sp, family = Fonts.Display, weight = FontWeight.Black, color = Palette.Red)
                            Txt(g.clock, 10.5.sp, weight = FontWeight.Bold, color = Palette.InkMuted, maxLines = 1)
                        }
                        GameState.POST -> {
                            Txt("FIM", 15.sp, family = Fonts.Display, weight = FontWeight.Black, color = Faint)
                            Txt(g.time, 10.5.sp, weight = FontWeight.Bold, color = Palette.InkMuted)
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (g.isEvent) {
                        Txt(g.a.name, 14.5.sp, weight = FontWeight.Bold, maxLines = 1)
                        // terminou: o pódio no lugar de só o vencedor
                        val txtF1 = if (g.state == GameState.POST && g.podio.isNotEmpty())
                            g.podio.mapIndexed { i, n -> "${i + 1}º $n" }.joinToString("  ") else g.b.name
                        Txt(txtF1, 13.5.sp, weight = if (g.state == GameState.POST) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (g.state == GameState.POST) Palette.Ink else Palette.InkMuted, maxLines = 1)
                    } else {
                        GameSide(g.a, g)
                        GameSide(g.b, g)
                    }
                }
                Spacer(Modifier.width(4.dp))
                Sino(g)
            }
            Column(Modifier.padding(start = 62.dp, top = 9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Txt(g.comp, 11.5.sp, color = Palette.InkMuted, maxLines = 1)
                if (g.note.isNotBlank()) Tag(g.note.uppercase(ptBR), solid = g.state == GameState.POST && (g.a.classified || g.b.classified))
                if (g.state != GameState.POST && g.channels.isNotEmpty()) Channels(g.channels)
            }
        }
    }
}

@Composable
private fun GameSide(s: Side, g: Game) {
    val st = sideStyle(s, g)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (s.logo != null) {
            Escudo(s.logo, s.abbr, 20.dp, dim = st.dim)
            Spacer(Modifier.width(8.dp))
        }
        Txt(s.name, 14.5.sp, weight = st.weight, color = st.color, maxLines = 1, modifier = Modifier.weight(1f))
        if (g.state == GameState.POST && s.classified) {
            Txt("CLASSIFICADO", 10.sp, weight = FontWeight.ExtraBold, color = Palette.Red, letterSpacing = 0.5.sp)
            Spacer(Modifier.width(6.dp))
        }
        Txt(s.score, 15.sp, family = Fonts.Display, weight = FontWeight.Black, color = st.color)
    }
}

@Composable
private fun Tag(text: String, solid: Boolean) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.clip(shape)
            .background(if (solid) Palette.Red else Color.Transparent)
            .border(1.dp, if (solid) Palette.Red else Palette.Red.copy(alpha = 0.6f), shape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Txt(text, 11.sp, weight = FontWeight.ExtraBold, color = if (solid) Color(0xFF0B0C0E) else Palette.Ink, maxLines = 2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Channels(list: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        list.forEach { c ->
            val mine = Jogos.owns(c)
            val shape = RoundedCornerShape(12.dp)
            Row(
                Modifier.height(24.dp).clip(shape)
                    .background(if (mine) Color(0x1AF4F6F8) else Color.Transparent)
                    .border(1.dp, if (mine) Color.Transparent else Color(0x2EF4F6F8), shape)
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (mine) Palette.Red else Color(0x59F4F6F8)))
                Spacer(Modifier.width(5.dp))
                Txt(c, 11.sp, weight = FontWeight.Bold, color = if (mine) Palette.Ink else Palette.InkMuted)
            }
        }
    }
}

@Composable
private fun Legend() {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 40.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(14.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Red))
            Spacer(Modifier.width(6.dp))
            Txt("ao vivo", 11.sp, color = Palette.InkMuted)
            Spacer(Modifier.width(14.dp))
            Txt("Nome forte", 11.sp, weight = FontWeight.ExtraBold)
            Spacer(Modifier.width(5.dp))
            Txt("venceu", 11.sp, color = Palette.InkMuted)
            Spacer(Modifier.width(14.dp))
            Box(Modifier.size(5.dp).clip(CircleShape).background(Palette.Red))
            Spacer(Modifier.width(6.dp))
            Txt("canal que você tem", 11.sp, color = Palette.InkMuted)
        }
        Spacer(Modifier.height(10.dp))
        Txt("Toque num jogo para ver tudo dele no Google.", 10.5.sp, color = Faint)
        Spacer(Modifier.height(4.dp))
        Txt("Placares: ESPN · Canais: Olhar Digital · A lista vira às 2h.", 10.5.sp, color = Faint)
    }
}

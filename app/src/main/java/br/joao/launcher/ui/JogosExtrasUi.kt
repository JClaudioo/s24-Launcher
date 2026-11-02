package br.joao.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.joao.launcher.data.Detalhe
import br.joao.launcher.data.ExtrasRepository
import br.joao.launcher.data.Game
import br.joao.launcher.data.GameState
import br.joao.launcher.data.JogosRepository
import br.joao.launcher.data.Posicao
import br.joao.launcher.data.TABELAS
import br.joao.launcher.data.Tabela
import br.joao.launcher.data.TimeFixo
import br.joao.launcher.data.TimesFixos
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ptBR = Locale("pt", "BR")
private val Apagado = Color(0x73F4F6F8)
private val Fundo = Color(0xFF050506)
private val CartaoBg = Color(0x0BF4F6F8)
private val CartaoLinha = Color(0x17F4F6F8)

// ------------------------------------------------------------------ pílula "Esportes" (tela inicial)

/** Pílula pequena, do tamanho do widget do Google. O pontinho vermelho = jogo seguido rolando. */
@Composable
fun EsportesPill(aoVivoSeguido: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(20.dp)
        Row(
            Modifier.height(40.dp).clip(shape).background(Color(0xD90A0A0C)).border(1.dp, Color(0x24F4F6F8), shape)
                .tap("Abrir esportes", onClick).padding(start = 7.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(26.dp).clip(CircleShape).background(Fundo).border(1.dp, Color(0x24F4F6F8), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Glyph("sp_fut", 16.dp) }
            Spacer(Modifier.width(9.dp))
            Txt("Esportes", 14.sp, weight = FontWeight.Bold)
            if (aoVivoSeguido) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(6.dp).clip(CircleShape).background(Palette.Red))
            }
        }
    }
}

// ------------------------------------------------------------------ próximo jogo e resumo de ontem

private val diaFmt = DateTimeFormatter.ofPattern("EEE dd/MM HH:mm", ptBR)

@Composable
fun ProximoCard(t: TimeFixo, g: Game?, pos: Posicao?, abrirTabela: (String) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0x1FE0352C), Color(0x0AE0352C))))
            .border(1.5.dp, Palette.Red.copy(alpha = 0.45f), shape).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph("star", 13.dp)
            Spacer(Modifier.width(7.dp))
            Txt("${t.nome.uppercase(ptBR)} · PRÓXIMO JOGO", 12.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp,
                maxLines = 1, modifier = Modifier.weight(1f))
            if (g != null) Txt(g.comp, 11.sp, color = Palette.InkMuted, maxLines = 1)
        }
        if (g != null) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Escudo(g.a.logo, g.a.abbr, 28.dp)
                Spacer(Modifier.width(8.dp))
                Txt(g.a.name, 15.sp, weight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.weight(1f))
                Txt("×", 13.sp, color = Palette.InkMuted)
                Txt(g.b.name, 15.sp, weight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 8.dp))
                Escudo(g.b.logo, g.b.abbr, 28.dp)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(g.start.format(diaFmt).replaceFirstChar { it.titlecase(ptBR) }, 15.sp, family = Fonts.Display, weight = FontWeight.Black,
                    modifier = Modifier.weight(1f))
                g.channels.take(2).forEach { c ->
                    Spacer(Modifier.width(5.dp))
                    Txt(c, 11.sp, weight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(11.dp)).background(Color(0x1AF4F6F8))
                        .padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
        if (pos != null) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1AF4F6F8)))
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).tap("Ver a tabela") { abrirTabela(pos.tabela) },
                verticalAlignment = Alignment.CenterVertically) {
                Txt("${pos.pos}º", 15.sp, family = Fonts.Display, weight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Txt("${pos.pts} pts", 12.5.sp, color = Palette.InkSoft, modifier = Modifier.weight(1f))
                Txt("Ver tabela ›", 12.5.sp, weight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun OntemCard(jogos: List<Game>, abrir: (Game) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(shape).background(CartaoBg).border(1.dp, CartaoLinha, shape).padding(14.dp),
    ) {
        Txt("RESUMO DE ONTEM", 12.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
        jogos.forEach { g ->
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth().tap("Ver o jogo") { abrir(g) }, verticalAlignment = Alignment.CenterVertically) {
                Escudo(g.a.logo, g.a.abbr, 20.dp)
                Spacer(Modifier.width(6.dp))
                val decidido = g.a.winner || g.b.winner
                Txt(g.a.name, 13.5.sp, weight = if (!decidido || g.a.winner) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (decidido && !g.a.winner) Apagado else Palette.Ink, maxLines = 1, modifier = Modifier.weight(1f))
                Txt("${g.a.score}–${g.b.score}", 14.sp, family = Fonts.Display, weight = FontWeight.Black)
                Txt(g.b.name, 13.5.sp, weight = if (!decidido || g.b.winner) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (decidido && !g.b.winner) Apagado else Palette.Ink, maxLines = 1,
                    modifier = Modifier.weight(1f).padding(start = 8.dp))
                Escudo(g.b.logo, g.b.abbr, 20.dp)
            }
        }
    }
}

// ------------------------------------------------------------------ cabeçalho das telas internas

@Composable
private fun Topo(titulo: String, sub: String, voltar: () -> Unit, direita: @Composable () -> Unit = {}) {
    Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).tap("Voltar", voltar), contentAlignment = Alignment.CenterStart) { Glyph("back", 24.dp) }
        Column(Modifier.weight(1f)) {
            Txt(titulo, 26.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, maxLines = 1)
            if (sub.isNotBlank()) Txt(sub, 12.sp, color = Palette.InkSoft, maxLines = 1)
        }
        direita()
    }
}

@Composable
private fun Chip(texto: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.height(36.dp).clip(shape).background(if (on) Palette.Ink else Color(0x0DF4F6F8))
            .border(1.dp, if (on) Palette.Ink else Color(0x24F4F6F8), shape).tap(texto, onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(texto, 13.sp, weight = FontWeight.Bold, color = if (on) Color(0xFF0B0C0E) else Palette.Ink) }
}

// ------------------------------------------------------------------ tabela

@Composable
fun TabelaScreen(extras: ExtrasRepository, path: String, voltar: () -> Unit, trocar: (String) -> Unit) {
    var tab by remember(path) { mutableStateOf<Tabela?>(null) }
    var carregou by remember(path) { mutableStateOf(false) }
    LaunchedEffect(path) {
        tab = extras.tabela(path)
        carregou = true
    }
    val lista = rememberLazyListState()
    // abre já rolada até o seu time
    LaunchedEffect(tab) {
        val t = tab ?: return@LaunchedEffect
        var idx = 1 // o item 0 é o cabeçalho com os chips
        var achou = -1
        for (g in t.grupos) {
            if (g.nome.isNotBlank() && t.grupos.size > 1) idx++
            idx++ // cabeçalho
            for (l in g.linhas) {
                if (achou < 0 && TimesFixos.de(l.nome) != null) achou = idx
                idx++
            }
        }
        if (achou > 3) lista.scrollToItem(achou - 3)
    }
    Box(Modifier.fillMaxSize().background(Fundo)) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), state = lista) {
            item {
                Topo("Tabela", "Seu time fica destacado", voltar)
                LazyRow(Modifier.padding(top = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp)) {
                    items(TABELAS, key = { it.first }) { (p, nome) -> Chip(nome, p == path) { trocar(p) } }
                }
            }
            val t = tab
            if (t == null) {
                item {
                    Txt(if (carregou) "Tabela indisponível agora." else "Buscando a tabela…", 14.sp, color = Palette.InkSoft,
                        modifier = Modifier.padding(20.dp))
                }
            } else {
                val cols = if (t.f1) listOf("PTS") else if (t.nba) listOf("V", "D", "%") else listOf("J", "SG", "PTS")
                for (g in t.grupos) {
                    if (g.nome.isNotBlank() && t.grupos.size > 1) item {
                        Txt(g.nome.uppercase(ptBR), 12.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp,
                            modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp))
                    }
                    item {
                        Row(Modifier.padding(horizontal = 28.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt("#", 11.sp, color = Apagado, modifier = Modifier.width(30.dp))
                            Txt(if (t.f1) "Piloto" else "Time", 11.sp, color = Apagado, modifier = Modifier.weight(1f))
                            cols.forEach { Txt(it, 11.sp, color = Apagado, modifier = Modifier.width(40.dp)) }
                        }
                    }
                    items(g.linhas) { l ->
                        val meu = TimesFixos.de(l.nome) != null
                        val shape = RoundedCornerShape(12.dp)
                        Row(
                            Modifier.padding(horizontal = 20.dp, vertical = 2.dp).fillMaxWidth().clip(shape)
                                .background(if (meu) Palette.Red.copy(alpha = 0.16f) else Color.Transparent)
                                .border(1.dp, if (meu) Palette.Red.copy(alpha = 0.5f) else Color.Transparent, shape)
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(Modifier.width(30.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(3.dp).height(14.dp).clip(RoundedCornerShape(2.dp))
                                    .background(l.cor?.let { Color(it) } ?: Color.Transparent))
                                Spacer(Modifier.width(5.dp))
                                Txt(l.pos.toString(), 13.sp, weight = FontWeight.Bold)
                            }
                            if (!t.f1) {
                                Escudo(l.logo, l.sigla, 22.dp)
                                Spacer(Modifier.width(8.dp))
                            }
                            Txt(l.nome, 13.5.sp, weight = if (meu) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
                            val vals = if (t.f1) listOf(l.pts) else if (t.nba) listOf(l.v, l.d, l.pct) else listOf(l.j, l.sg, l.pts)
                            vals.forEachIndexed { i, v ->
                                Txt(v, 13.sp, weight = if (i == vals.lastIndex) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 1,
                                    modifier = Modifier.width(40.dp))
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(30.dp)) }
            }
        }
    }
}

// ------------------------------------------------------------------ detalhes do jogo

@Composable
fun DetalheScreen(extras: ExtrasRepository, repo: JogosRepository, inicial: Game, voltar: () -> Unit, google: (Game) -> Unit) {
    val dia by repo.state.collectAsState()
    // o placar acompanha a lista do dia (que se atualiza sozinha)
    val g = dia?.games?.firstOrNull { it.id == inicial.id } ?: inicial
    var det by remember(inicial.id) { mutableStateOf<Detalhe?>(null) }
    var carregou by remember(inicial.id) { mutableStateOf(false) }
    val futebol = g.league.path.startsWith("soccer/")
    var aba by remember(inicial.id) { mutableStateOf(if (futebol) "lances" else "est") }
    LaunchedEffect(inicial.id) {
        while (true) {
            extras.detalhe(g)?.let { det = it }
            carregou = true
            // ao vivo: busca os lances de novo a cada minuto
            val agora = repo.state.value?.games?.firstOrNull { it.id == inicial.id } ?: inicial
            if (agora.state != GameState.LIVE) break
            delay(60_000)
        }
    }
    Box(Modifier.fillMaxSize().background(Fundo)) {
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
            item {
                Topo(
                    g.comp,
                    when (g.state) {
                        GameState.LIVE -> "AO VIVO · ${g.clock}"
                        GameState.POST -> "Encerrado"
                        GameState.PRE -> "Hoje ${g.time}"
                    },
                    voltar,
                ) { Sino(g) }
                // placar grande
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    LadoDetalhe(g, true, Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt(if (g.state == GameState.PRE) g.time else "${g.a.score} – ${g.b.score}", 34.sp, family = Fonts.Display, weight = FontWeight.Black)
                        if (g.state == GameState.LIVE) Txt(g.clock.ifBlank { "AO VIVO" }, 12.sp, weight = FontWeight.ExtraBold, color = Palette.Red)
                    }
                    LadoDetalhe(g, false, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.Center) {
                    val abas = if (futebol) listOf("lances" to "Lances", "escal" to "Escalações", "est" to "Estatísticas") else listOf("est" to "Estatísticas")
                    abas.forEachIndexed { i, (id, nome) ->
                        if (i > 0) Spacer(Modifier.width(8.dp))
                        Chip(nome, aba == id) { aba = id }
                    }
                }
            }
            val d = det
            if (d == null) {
                item {
                    Txt(if (carregou) "Sem detalhes para este jogo." else "Buscando os detalhes…", 14.sp, color = Palette.InkSoft,
                        modifier = Modifier.padding(20.dp))
                }
            } else when (aba) {
                "lances" -> {
                    if (d.lances.isEmpty()) item {
                        Txt(if (g.state == GameState.PRE) "O jogo ainda não começou." else "Nenhum gol ou cartão até agora.", 14.sp,
                            color = Palette.InkSoft, modifier = Modifier.padding(20.dp))
                    }
                    items(d.lances) { l ->
                        Row(Modifier.padding(horizontal = 24.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt(l.min, 12.5.sp, color = Palette.InkMuted, modifier = Modifier.width(44.dp))
                            if (l.gol) Glyph("ball", 16.dp)
                            else Box(Modifier.width(10.dp).height(14.dp).clip(RoundedCornerShape(2.dp))
                                .background(if (l.vermelho) Palette.Red else Color(0xFFEF9F27)))
                            Spacer(Modifier.width(10.dp))
                            Txt("${if (l.gol) "Gol" else if (l.vermelho) "Vermelho" else "Amarelo"} · ${l.quem}", 13.5.sp,
                                weight = if (l.gol) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (l.gol) Palette.Ink else Palette.InkSoft, maxLines = 2, modifier = Modifier.weight(1f))
                            Txt(if (l.casa) g.a.abbr else g.b.abbr, 11.sp, color = Palette.InkMuted)
                        }
                    }
                }
                "escal" -> {
                    if (d.escal.none { it.titulares.isNotEmpty() }) item {
                        Txt("As escalações saem perto do começo do jogo.", 14.sp, color = Palette.InkSoft, modifier = Modifier.padding(20.dp))
                    } else item {
                        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            d.escal.take(2).forEach { e ->
                                Column(Modifier.weight(1f)) {
                                    Txt(e.time + if (e.formacao.isNotBlank()) " · ${e.formacao}" else "", 12.sp, family = Fonts.Tech,
                                        weight = FontWeight.SemiBold, letterSpacing = 1.sp, maxLines = 2)
                                    Spacer(Modifier.height(6.dp))
                                    e.titulares.forEach { n -> Txt(n, 13.sp, maxLines = 1, modifier = Modifier.padding(vertical = 3.dp)) }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (d.est.isEmpty()) item {
                        Txt("As estatísticas aparecem quando o jogo começa.", 14.sp, color = Palette.InkSoft, modifier = Modifier.padding(20.dp))
                    }
                    items(d.est) { e ->
                        Column(Modifier.padding(horizontal = 24.dp, vertical = 7.dp)) {
                            Row {
                                Txt(e.a, 13.sp, weight = FontWeight.ExtraBold)
                                Txt(e.nome, 12.sp, color = Palette.InkMuted, maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                                    )
                                Txt(e.b, 13.sp, weight = FontWeight.ExtraBold)
                            }
                            Spacer(Modifier.height(5.dp))
                            val va = e.a.replace(",", ".").trimEnd('%').toFloatOrNull() ?: 0f
                            val vb = e.b.replace(",", ".").trimEnd('%').toFloatOrNull() ?: 0f
                            val tot = (va + vb).takeIf { it > 0f } ?: 1f
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x26F4F6F8)),
                                    contentAlignment = Alignment.CenterEnd) {
                                    Box(Modifier.fillMaxWidth(va / tot).height(5.dp).background(Palette.Red))
                                }
                                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x26F4F6F8)),
                                    contentAlignment = Alignment.CenterStart) {
                                    Box(Modifier.fillMaxWidth(vb / tot).height(5.dp).background(Palette.Ink))
                                }
                            }
                        }
                    }
                }
            }
            item {
                Row(
                    Modifier.padding(20.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, Color(0x2EF4F6F8), RoundedCornerShape(14.dp))
                        .tap("Ver no Google") { google(g) }.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { Txt("Ver no Google ›", 13.5.sp, weight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun LadoDetalhe(g: Game, casa: Boolean, modifier: Modifier) {
    val l = if (casa) g.a else g.b
    val perdeu = g.state == GameState.POST && (g.a.winner || g.b.winner) && !l.winner
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Escudo(l.logo, l.abbr, 52.dp, dim = perdeu)
        Spacer(Modifier.height(6.dp))
        Txt(l.name, 14.sp, weight = FontWeight.Bold, color = if (perdeu) Apagado else Palette.Ink, maxLines = 2)
    }
}

package br.joao.launcher.ilha

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.joao.launcher.data.Game
import br.joao.launcher.data.GameState
import br.joao.launcher.data.Seguidos
import br.joao.launcher.media.NowPlaying
import br.joao.launcher.ui.Escudo
import br.joao.launcher.ui.Fonts
import br.joao.launcher.ui.tap
import kotlinx.coroutines.delay

/** A ilha continua escura (fica em volta da câmera), mesmo com o launcher claro. */
private object Palette {
    val Ink = Color(0xFFF4F6F8)
    val InkSoft = Color(0xD1F4F6F8)
    val InkMuted = Color(0x9EF4F6F8)
    val Red = Color(0xFFE0352C)
}

@Composable
private fun Txt(
    text: String,
    size: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    family: androidx.compose.ui.text.font.FontFamily = Fonts.Body,
    weight: FontWeight = FontWeight.Medium,
    color: Color = Palette.Ink,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    letterSpacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) = br.joao.launcher.ui.Txt(text, size, modifier, family, weight, color, lineHeight, letterSpacing, maxLines)

@Composable
private fun Glyph(
    name: String,
    size: androidx.compose.ui.unit.Dp = 24.dp,
    modifier: Modifier = Modifier,
    tint: Color = Palette.Ink,
    accent: Color = Palette.Red,
) = br.joao.launcher.ui.Glyph(name, size, modifier, tint, accent)

private val Preto = Color(0xFF050506)
private val Linha = Color(0x24F4F6F8)
private val Apagado = Color(0x73F4F6F8)

private fun sigla(nome: String, abbr: String) = (abbr.ifBlank { nome.take(3) }).uppercase().take(4)

/** Relógio da F1 em português: "Lap 41/71" → "V41", "In Progress" → "AO VIVO". */
private fun relogioCurto(g: Game): String {
    val c = g.clock
    Regex("(?i)lap\\s*(\\d+)").find(c)?.let { return "V${it.groupValues[1]}" }
    if (c.contains("interv", true) || c.contains("half", true)) return "INT"
    if (c.isBlank() || c.contains("progress", true) || c.length > 7) return "VIVO"
    return c
}

/** "Mexico City GP" → "México"; "GP do México" → "México". */
private fun gpCurto(nome: String): String = nome
    .replace(Regex("(?i)grand prix|grande prêmio|\\bgp\\b|\\bdo\\b|\\bda\\b|\\bde\\b|\\bcity\\b"), "")
    .replace("Mexico", "México").replace("Sao Paulo", "São Paulo").trim().replace(Regex("\\s+"), " ")

/**
 * Pílula da esquerda: placar do jogo seguido (rodízio) ou o aviso vermelho de gol/começo/fim.
 * [maxLargura] = espaço entre o relógio da barra e a câmera (não pode passar disso).
 */
@Composable
fun ChipJogos(jogos: List<Game>, indice: Int, aviso: Aviso?, maxLargura: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(Modifier.fillMaxHeight().widthIn(max = maxLargura), contentAlignment = Alignment.CenterEnd) {
        val shape = RoundedCornerShape(13.dp)
        if (aviso != null) {
            Row(
                Modifier.height(26.dp).clip(shape).background(Palette.Red).tap("Ver os jogos seguidos", onClick).padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(aviso.texto, 11.5.sp, weight = FontWeight.ExtraBold, color = Color(0xFF0B0C0E), maxLines = 1)
            }
            return@Box
        }
        if (jogos.isEmpty()) return@Box
        val g = jogos[indice % jogos.size]
        Row(
            Modifier.height(26.dp).clip(shape).background(Preto).border(1.dp, Palette.Red.copy(alpha = 0.6f), shape)
                .tap("Ver os jogos seguidos", onClick).padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (g.isEvent) {
                Spacer(Modifier.width(4.dp))
                Txt("F1", 11.5.sp, weight = FontWeight.ExtraBold, color = Palette.Red)
                Spacer(Modifier.width(4.dp))
                Txt(gpCurto(g.a.name), 11.5.sp, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            } else {
                Escudo(g.a.logo, sigla(g.a.name, g.a.abbr), 16.dp)
                Spacer(Modifier.width(4.dp))
                // o placar nunca encolhe (antes ele virava "6…" para caber o "AO VIVO")
                Txt("${g.a.score.ifBlank { "0" }}–${g.b.score.ifBlank { "0" }}", 12.5.sp, family = Fonts.Display, weight = FontWeight.Black,
                    maxLines = 1)
                Spacer(Modifier.width(4.dp))
                Escudo(g.b.logo, sigla(g.b.name, g.b.abbr), 16.dp)
            }
            Spacer(Modifier.width(5.dp))
            // se faltar espaço, quem encolhe é o minuto, não o placar
            Txt(relogioCurto(g), 11.sp, weight = FontWeight.ExtraBold, color = Palette.Red, maxLines = 1,
                modifier = Modifier.weight(1f, fill = false))
            // quantos jogos estão no rodízio: pontinhos (o atual em vermelho) em vez de "3/4", ocupa menos
            if (jogos.size > 1) {
                Spacer(Modifier.width(5.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (i in 0 until minOf(jogos.size, 4)) {
                        Box(Modifier.size(3.dp).clip(CircleShape).background(if (i == indice % jogos.size) Palette.Red else Apagado))
                    }
                }
            }
        }
    }
}

/** Pílula da direita: capa do álbum e as barrinhas. */
@Composable
fun ChipMusica(np: NowPlaying?, onClick: () -> Unit) {
    if (np == null) return
    Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(13.dp)
        Row(
            Modifier.height(26.dp).clip(shape).background(Preto).border(1.dp, Linha, shape)
                .tap("Música", onClick).padding(start = 4.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Capa(np, 18.dp, 5.dp)
            Spacer(Modifier.width(7.dp))
            Barrinhas(np.playing)
        }
    }
}

@Composable
private fun Capa(np: NowPlaying?, tam: androidx.compose.ui.unit.Dp, raio: androidx.compose.ui.unit.Dp) {
    val art = np?.art
    Box(Modifier.size(tam).clip(RoundedCornerShape(raio)).background(Color(0xFF2A2B30)), contentAlignment = Alignment.Center) {
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Glyph("music", tam * 0.6f, tint = Apagado)
    }
}

/** Quatro barrinhas que sobem e descem enquanto toca (vermelha, branca, vermelha, branca). */
@Composable
private fun Barrinhas(tocando: Boolean) {
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(tocando) {
        while (tocando) {
            delay(180)
            t++
        }
    }
    Row(Modifier.height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0..3) {
            val alvo = if (tocando) (3 + ((t * 7 + i * 5) % 11)).toFloat() else 5f
            val h by animateFloatAsState(alvo, tween(170), label = "barra")
            Box(Modifier.width(2.5.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(if (i % 2 == 0) Palette.Red else Palette.Ink))
        }
    }
}

// ------------------------------------------------------------------ painéis (abrem embaixo da câmera)

@Composable
private fun Painel(conteudo: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Preto).border(1.dp, Linha, shape).padding(horizontal = 16.dp, vertical = 14.dp),
    ) { conteudo() }
}

/** Toque no placar: todos os jogos seguidos (São Paulo em destaque) e "Ver todos os jogos". */
@Composable
fun PainelJogos(jogos: List<Game>, seguidos: Seguidos, abrirJogo: (Game) -> Unit, verTodos: () -> Unit) {
    val ids by seguidos.ids.collectAsState()
    Painel {
        val vivos = jogos.count { it.state == GameState.LIVE }
        Txt(
            if (vivos > 0) "SEGUINDO · $vivos AO VIVO" else "SEGUINDO", 11.sp, family = Fonts.Tech, weight = FontWeight.SemiBold,
            color = if (vivos > 0) Palette.Red else Palette.InkSoft, letterSpacing = 1.5.sp,
        )
        Spacer(Modifier.height(10.dp))
        if (jogos.isEmpty()) {
            Txt("Nenhum jogo seguido hoje. Toque no sininho de um jogo na tela Jogos.", 13.sp, color = Palette.InkSoft)
        }
        val sp = jogos.firstOrNull { it.isSaoPaulo }
        if (sp != null) {
            Row(Modifier.fillMaxWidth().tap("Ver no Google") { abrirJogo(sp) }, verticalAlignment = Alignment.CenterVertically) {
                Escudo(sp.a.logo, sigla(sp.a.name, sp.a.abbr), 26.dp)
                Spacer(Modifier.width(8.dp))
                Txt(sp.a.name, 15.sp, weight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.weight(1f))
                Txt(
                    if (sp.state == GameState.PRE) sp.time else "${sp.a.score} – ${sp.b.score}", 22.sp,
                    family = Fonts.Display, weight = FontWeight.Black,
                )
                Txt(sp.b.name, 15.sp, color = Palette.InkSoft, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 8.dp))
                Escudo(sp.b.logo, sigla(sp.b.name, sp.b.abbr), 26.dp)
            }
            val extra = listOfNotNull(
                sp.clock.takeIf { sp.state == GameState.LIVE && it.isNotBlank() },
                sp.scorers.takeIf { it.isNotEmpty() }?.joinToString(", "),
                sp.channels.takeIf { sp.state != GameState.POST && it.isNotEmpty() }?.take(2)?.joinToString(" · "),
            ).joinToString(" · ")
            if (extra.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Txt(extra, 11.5.sp, color = Palette.InkMuted, maxLines = 2)
            }
            Spacer(Modifier.height(10.dp))
        }
        jogos.filter { it !== sp }.sortedBy { if (it.state == GameState.LIVE) 0 else 1 }.forEach { g ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(3.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(if (g.state == GameState.LIVE) Palette.Red else Linha))
                Spacer(Modifier.width(8.dp))
                Row(Modifier.weight(1f).tap("Ver no Google") { abrirJogo(g) }, verticalAlignment = Alignment.CenterVertically) {
                    Txt(
                        when (g.state) {
                            GameState.LIVE -> g.clock.ifBlank { "AO VIVO" }
                            GameState.POST -> "FIM"
                            GameState.PRE -> g.time
                        },
                        12.sp, weight = FontWeight.ExtraBold, color = if (g.state == GameState.LIVE) Palette.Red else Palette.InkSoft,
                        maxLines = 1, modifier = Modifier.width(52.dp),
                    )
                    Txt(
                        if (g.isEvent) "${g.a.name} · ${g.b.name}"
                        else "${g.a.name} ${if (g.state == GameState.PRE) "×" else "${g.a.score}–${g.b.score}"} ${g.b.name}",
                        13.5.sp, weight = FontWeight.SemiBold, maxLines = 1,
                    )
                }
                val on = ids.let { seguidos.segue(g) }
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (on) Palette.Red.copy(alpha = 0.18f) else Color.Transparent)
                        .tap(if (on) "Parar de seguir" else "Seguir") { seguidos.alternar(g) },
                    contentAlignment = Alignment.Center,
                ) { Glyph(if (on) "sino_on" else "sino", 16.dp, tint = if (on) Palette.Red else Apagado) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x0FF4F6F8)).tap("Ver todos os jogos", verTodos)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph("ball", 16.dp)
            Spacer(Modifier.width(8.dp))
            Txt("Ver todos os jogos de hoje", 13.sp, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Txt("›", 15.sp, color = Palette.InkSoft)
        }
    }
}

/** Toque na música: capa, nome, tempo e controles. */
@Composable
fun PainelMusica(np: NowPlaying?, playPause: () -> Unit, next: () -> Unit, previous: () -> Unit, abrirApp: () -> Unit) {
    Painel {
        if (np == null) {
            Txt("Nada tocando", 15.sp, weight = FontWeight.Bold)
            return@Painel
        }
        var pos by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(np) {
            while (true) {
                pos = if (np.durationMs > 0) (np.positionNow().toFloat() / np.durationMs).coerceIn(0f, 1f) else 0f
                if (!np.playing) break
                delay(500)
            }
        }
        Row(Modifier.fillMaxWidth().tap("Abrir ${np.app}", abrirApp), verticalAlignment = Alignment.CenterVertically) {
            Capa(np, 48.dp, 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Txt(np.title, 15.sp, weight = FontWeight.Bold, maxLines = 1)
                Txt(listOf(np.artist, np.app).filter { it.isNotBlank() }.joinToString(" · "), 12.sp, color = Palette.InkMuted, maxLines = 1)
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x2EF4F6F8))) {
            Box(Modifier.fillMaxWidth(pos).height(3.dp).background(Palette.Red))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).tap("Anterior", previous), contentAlignment = Alignment.Center) { Glyph("prev", 22.dp) }
            Spacer(Modifier.width(18.dp))
            Box(Modifier.size(52.dp).clip(CircleShape).background(Palette.Ink).tap("Tocar ou pausar", playPause), contentAlignment = Alignment.Center) {
                Glyph(if (np.playing) "pause" else "play", 22.dp, tint = Color(0xFF0B0C0E))
            }
            Spacer(Modifier.width(18.dp))
            Box(Modifier.size(48.dp).tap("Próxima", next), contentAlignment = Alignment.Center) { Glyph("next", 22.dp) }
        }
    }
}

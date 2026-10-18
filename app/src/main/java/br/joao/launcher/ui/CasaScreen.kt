package br.joao.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.joao.launcher.data.CasaState
import br.joao.launcher.media.NowPlaying

class CasaActions(
    val close: () -> Unit,
    val acPower: () -> Unit,
    val acMinus: () -> Unit,
    val acPlus: () -> Unit,
    val acMode: () -> Unit,
    val acSleep: () -> Unit,
    val acTurbo: () -> Unit,
    val musicPrev: () -> Unit,
    val musicToggle: () -> Unit,
    val musicNext: () -> Unit,
    /** Pausa a música do celular e continua no Echo, do mesmo ponto. */
    val sendToEcho: () -> Unit,
    /** Volume da música do Echo (0 a 100). */
    val volume: (Int) -> Unit,
    /** Desligar o ar sozinho: próxima opção (não, 1 h, 2 h, 04:00, 06:00). */
    val acOff: () -> Unit,
    /** Timer do Echo (3.2). */
    val timerStart: (Int) -> Unit,
    val timerAdd1: () -> Unit,
    val timerToggle: () -> Unit,
    val timerCancel: () -> Unit,
    val timerOther: () -> Unit,
    val sceneSleep: () -> Unit,
    val sceneOff: () -> Unit,
)

private val TechLabel = 12.sp

@Composable
private fun SectionLabel(glyph: String, text: String, chevron: Boolean = false, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Glyph(glyph, 18.dp)
        Spacer(Modifier.width(8.dp))
        Txt(text, TechLabel, family = Fonts.Tech, weight = FontWeight.SemiBold, color = Palette.InkMuted, letterSpacing = 1.5.sp)
        if (chevron) {
            Spacer(Modifier.width(4.dp))
            Glyph("chev", 14.dp, tint = Palette.InkMuted)
        }
    }
}

// ------------------------------------------------------------------ widget da tela inicial

/** Widget Casa: ao lado das baterias, no mesmo estilo delas. Toque abre o cartão. */
@Composable
fun CasaWidget(casa: CasaState?, onOpen: () -> Unit, onNight: () -> Unit, modifier: Modifier = Modifier) {
    val home = casa != null
    // Toque abre o cartão; toque longo apaga a tela do Echo (modo noturno, 3.2)
    Column(
        modifier
            .alpha(if (home) 1f else 0.45f)
            .semantics { contentDescription = "Casa: ar, luz e música. Toque longo: apaga ou acende a tela do Echo" }
            .pointerInput(Unit) { detectTapGestures(onTap = { onOpen() }, onLongPress = { onNight() }) },
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt("CASA", TechLabel, family = Fonts.Tech, weight = FontWeight.SemiBold, color = Palette.InkMuted, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (home) Palette.Red else Palette.Ink.copy(alpha = 0.35f)))
            Spacer(Modifier.width(5.dp))
            Txt(if (casa?.pairing == true) "Permitir no Echo" else if (casa?.night == true) "Echo apagado" else if (home) "Echo" else "Fora de casa", 10.5.sp, weight = FontWeight.SemiBold, color = Palette.InkMuted)
        }
        Spacer(Modifier.height(12.dp))
        val acText = when {
            casa == null -> "—"
            !casa.acConfigured -> "—"
            casa.acOn -> "${casa.acTarget}° ${casa.acModeLabel}"
            else -> "Desligado"
        }
        WidgetRow("snow", "Ar", acText, big = true, valueColor = if (casa?.acOn == true) Palette.Ink else Palette.InkMuted)
        Spacer(Modifier.height(12.dp))
        WidgetRow("bulb", "Luz", "em breve", modifier = Modifier.alpha(0.55f))
        Spacer(Modifier.height(12.dp))
        // Só a música do Echo; a do celular fica no player da tela inicial
        val playing = casa?.musicPlaying == true
        WidgetRow("speaker", "Música", if (playing) "tocando" else "parada", valueColor = if (playing) Palette.Red else Palette.InkMuted)
    }
}

@Composable
private fun WidgetRow(
    glyph: String,
    label: String,
    value: String,
    big: Boolean = false,
    valueColor: Color = Palette.Ink,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Glyph(glyph, 20.dp)
        Spacer(Modifier.width(10.dp))
        Txt(label, 11.5.sp, weight = FontWeight.SemiBold, color = Palette.InkSoft, modifier = Modifier.weight(1f))
        if (big) {
            Txt(value, 15.sp, family = Fonts.Display, weight = FontWeight.ExtraBold, color = valueColor, maxLines = 1)
        } else {
            Txt(value, 11.5.sp, weight = FontWeight.Bold, color = valueColor, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ cartão Casa

@Composable
fun CasaSheet(casa: CasaState?, phone: NowPlaying?, actions: CasaActions) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xB8050506))
            .pointerInput(Unit) { detectTapGestures { actions.close() } },
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(top = 54.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Palette.Panel)
                .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .pointerInput(Unit) {
                    // Tocar dentro do cartão não fecha; arrastar para baixo fecha
                    var total = 0f
                    detectVerticalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (total > 80.dp.toPx()) actions.close() },
                        onVerticalDrag = { _, dy -> total += dy },
                    )
                }
                .pointerInput(Unit) { detectTapGestures { } }
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 22.dp),
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp)
                    .clip(RoundedCornerShape(2.dp)).background(Palette.Ink.copy(alpha = 0.25f)),
            )
            Spacer(Modifier.height(18.dp))

            // Cabeçalho, no estilo da gaveta
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Txt("Casa", 30.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 0.5.sp, lineHeight = 30.sp)
                    Spacer(Modifier.height(4.dp))
                    Txt(casa?.acRoom?.let { "Quarto $it °C" } ?: "Quarto", 12.sp, color = Palette.InkMuted)
                }
                Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (casa != null) Palette.Red else Palette.Ink.copy(alpha = 0.35f)))
                    Spacer(Modifier.width(6.dp))
                    Txt(if (casa != null) "Echo conectado" else "Echo fora de alcance", 11.5.sp, weight = FontWeight.SemiBold, color = Palette.InkSoft)
                }
            }

            if (casa != null && casa.pairing) {
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
                Spacer(Modifier.height(14.dp))
                Txt("Permita este celular no Echo", 16.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Txt(
                    "Apareceu um aviso na tela do Echo: toque em Permitir. Só precisa fazer isso uma vez. " +
                        "Se o aviso sumiu, feche e abra este cartão de novo.",
                    12.5.sp, color = Palette.InkMuted,
                )
            } else if (casa == null) {
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
                Spacer(Modifier.height(14.dp))
                Txt("Não encontrei o Echo na rede", 16.sp, weight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Txt(
                    "O controle funciona no Wi-Fi de casa, com o Echo ligado no launcher 3.1.1 ou mais novo. " +
                        "Se continuar assim, digite o IP do Echo em Gaveta › Mais opções › Endereço do Echo.",
                    12.5.sp, color = Palette.InkMuted,
                )
            } else {
                AcSection(casa, actions)
                LightSection()
                MusicSection(casa, phone, actions)
                TimerSection(casa, actions)
            }

            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().alpha(if (casa != null) 1f else 0.4f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SceneButton("moon", "Dormir", Modifier.weight(1f)) { if (casa != null) actions.sceneSleep() }
                SceneButton("power", "Desligar tudo", Modifier.weight(1f), red = true) { if (casa != null) actions.sceneOff() }
            }
        }
    }
}

@Composable
private fun AcSection(casa: CasaState, actions: CasaActions) {
    Spacer(Modifier.height(18.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
    Spacer(Modifier.height(12.dp))
    SectionLabel("snow", "AR-CONDICIONADO")
    Spacer(Modifier.height(12.dp))
    if (!casa.acConfigured) {
        Txt("Ar não configurado no Echo", 13.sp, color = Palette.InkMuted)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(
                "${casa.acTarget}°", 60.sp, family = Fonts.Display, weight = FontWeight.Black,
                lineHeight = 60.sp, letterSpacing = (-1).sp,
                color = if (casa.acOn) Palette.Ink else Palette.Ink.copy(alpha = 0.4f),
            )
            Spacer(Modifier.height(4.dp))
            Txt(
                if (casa.acOn) "${casa.acModeLabel} · ventilação ${casa.acFanLabel.lowercase()}" else "Desligado",
                12.5.sp, color = Palette.InkSoft, maxLines = 1,
            )
        }
        RoundOutline("minus", "Diminuir temperatura", actions.acMinus)
        Spacer(Modifier.width(10.dp))
        RoundOutline("plus", "Aumentar temperatura", actions.acPlus)
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .then(
                    if (casa.acOn) Modifier.background(Palette.Red)
                    else Modifier.border(1.5.dp, Palette.Ink.copy(alpha = 0.5f), CircleShape),
                )
                .tap("Liga ou desliga o ar", actions.acPower),
            contentAlignment = Alignment.Center,
        ) { Glyph("power", 20.dp, tint = if (casa.acOn) Palette.Night else Palette.Ink) }
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth()) {
        TabOption(casa.acModeLabel, active = false, dim = false, modifier = Modifier.weight(1f), onClick = actions.acMode)
        TabOption("Dormir", active = casa.acSleep, modifier = Modifier.weight(1f), onClick = actions.acSleep)
        TabOption("Turbo", active = casa.acTurbo, modifier = Modifier.weight(1f), onClick = actions.acTurbo)
        // Desligar sozinho (3.2): cada toque troca a opção
        val off = casa.acOn && casa.acOffAt.isNotBlank()
        TabOption(if (off) "Até ${casa.acOffAt}" else "Desligar", active = off, modifier = Modifier.weight(1f), onClick = actions.acOff)
    }
}

@Composable
private fun LightSection() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).alpha(0.5f), verticalAlignment = Alignment.CenterVertically) {
        Glyph("bulb", 18.dp)
        Spacer(Modifier.width(8.dp))
        Txt("LUZ", TechLabel, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
        Txt("em breve", 12.sp, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun MusicSection(casa: CasaState, phone: NowPlaying?, actions: CasaActions) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
    Spacer(Modifier.height(12.dp))
    // Celular tocando: faixa com o botão que passa a música para o Echo
    if (phone != null && phone.playing && phone.title.isNotBlank()) {
        PhoneStrip(phone, actions.sendToEcho)
        Spacer(Modifier.height(12.dp))
    }
    SectionLabel("speaker", "MÚSICA NO ECHO")
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(if (casa.musicActive) casa.musicTitle.ifBlank { "Sem título" } else "Nada tocando no Echo", 16.sp, weight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Txt(casa.musicArtist, 12.5.sp, color = Palette.InkSoft, maxLines = 1)
        }
        Box(Modifier.size(40.dp, 44.dp).tap("Anterior", actions.musicPrev), contentAlignment = Alignment.Center) { Glyph("prev", 20.dp) }
        Box(
            Modifier.size(52.dp).clip(CircleShape).border(1.5.dp, Palette.Ink, CircleShape).tap("Tocar ou pausar", actions.musicToggle),
            contentAlignment = Alignment.Center,
        ) { Glyph(if (casa.musicPlaying) "pause" else "play", 22.dp) }
        Box(Modifier.size(40.dp, 44.dp).tap("Próxima", actions.musicNext), contentAlignment = Alignment.Center) { Glyph("next", 20.dp) }
    }
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Glyph("vol", 18.dp)
        Spacer(Modifier.width(10.dp))
        VolumeBar(casa.volume, actions.volume, Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Txt("Echo ${casa.volume}%", 11.sp, color = Palette.InkMuted, modifier = Modifier.width(64.dp))
    }
}

@Composable
private fun PhoneStrip(phone: NowPlaying, onSend: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Ink.copy(alpha = 0.06f))
            .border(1.dp, Palette.Ink.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph("phone", 20.dp, tint = Palette.InkSoft)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt("TOCANDO NO CELULAR", 10.5.sp, weight = FontWeight.SemiBold, color = Palette.InkMuted, letterSpacing = 1.sp)
            Spacer(Modifier.height(1.dp))
            val name = listOf(phone.title, phone.artist).filter { it.isNotBlank() }.joinToString(" · ")
            Txt(name, 14.sp, weight = FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.width(12.dp))
        Row(
            Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Palette.Red)
                .tap("Passar a música do celular para o Echo", onSend)
                .padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph("send", 18.dp, tint = Color(0xFF0B0C0E), accent = Color(0xFF0B0C0E))
            Spacer(Modifier.width(6.dp))
            Txt("Echo", 13.sp, weight = FontWeight.ExtraBold, color = Color(0xFF0B0C0E))
        }
    }
}

@Composable
private fun TimerSection(casa: CasaState, actions: CasaActions) {
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
    Spacer(Modifier.height(12.dp))
    SectionLabel("timer", "TIMER NO ECHO")
    Spacer(Modifier.height(10.dp))
    if (casa.timerState == "idle") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15).forEach { min ->
                ChipButton("$min min", Modifier.weight(1f)) { actions.timerStart(min) }
            }
            ChipButton("Outro", Modifier.weight(1f), actions.timerOther)
        }
        return
    }
    // Rodando ou pausado: conta sozinho a cada segundo, entre as leituras do Echo
    var now by remember { mutableLongStateOf(casa.timerLeftNow()) }
    LaunchedEffect(casa) {
        while (true) {
            now = casa.timerLeftNow()
            kotlinx.coroutines.delay(500)
        }
    }
    val paused = casa.timerState == "paused"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(
                formatLeft(now) + if (paused) " · pausado" else "", 34.sp, family = Fonts.Display, weight = FontWeight.Black,
                lineHeight = 34.sp, color = if (paused) Palette.Ink.copy(alpha = 0.55f) else Palette.Ink, maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            val frac = if (casa.timerTotalMs > 0) (now.toFloat() / casa.timerTotalMs).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0x33F4F6F8))) {
                Box(Modifier.fillMaxWidth(frac).height(3.dp).background(Palette.Red))
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(48.dp).clip(CircleShape).border(1.5.dp, Palette.Ink.copy(alpha = 0.5f), CircleShape).tap("Mais 1 minuto", actions.timerAdd1),
            contentAlignment = Alignment.Center,
        ) { Txt("+1", 12.5.sp, weight = FontWeight.ExtraBold) }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.size(48.dp).clip(CircleShape).border(1.5.dp, Palette.Ink, CircleShape).tap("Pausar ou continuar o timer", actions.timerToggle),
            contentAlignment = Alignment.Center,
        ) { Glyph(if (paused) "play" else "pause", 20.dp) }
        Spacer(Modifier.width(10.dp))
        RoundOutline("close", "Cancelar o timer", actions.timerCancel)
    }
}

@Composable
private fun ChipButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(22.dp))
            .border(1.5.dp, Palette.Ink.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
            .tap(text, onClick),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 13.5.sp, weight = FontWeight.Bold) }
}

private fun formatLeft(ms: Long): String {
    val s = (ms + 999) / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** Barra fina de volume: tocar ou arrastar muda o valor (envia ao soltar). */
@Composable
private fun VolumeBar(value: Int, onChange: (Int) -> Unit, modifier: Modifier) {
    var dragging by remember { mutableFloatStateOf(-1f) }
    BoxWithConstraints(modifier.height(32.dp)) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val frac = if (dragging >= 0f) dragging else value / 100f
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(widthPx) {
                    detectTapGestures { pos -> onChange(((pos.x / widthPx) * 100).toInt().coerceIn(0, 100)) }
                }
                .pointerInput(widthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { pos -> dragging = (pos.x / widthPx).coerceIn(0f, 1f) },
                        onDragEnd = {
                            onChange((dragging * 100).toInt().coerceIn(0, 100))
                            dragging = -1f
                        },
                        onDragCancel = { dragging = -1f },
                        onHorizontalDrag = { change, _ -> dragging = (change.position.x / widthPx).coerceIn(0f, 1f) },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0x38F4F6F8)))
            Box(Modifier.fillMaxWidth(frac).height(2.dp).background(Palette.Red))
        }
    }
}

@Composable
private fun RoundOutline(glyph: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).border(1.5.dp, Palette.Ink.copy(alpha = 0.5f), CircleShape).tap(label, onClick),
        contentAlignment = Alignment.Center,
    ) { Glyph(glyph, 20.dp) }
}

@Composable
private fun TabOption(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    dim: Boolean = true,
    big: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier.height(if (big) 48.dp else 44.dp).tap(text, onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Txt(
            text, if (big) 13.5.sp else 12.5.sp, weight = if (big) FontWeight.Bold else FontWeight.SemiBold,
            color = if (active || !dim) Palette.Ink else Palette.Ink.copy(alpha = 0.55f), maxLines = 1,
        )
        Spacer(Modifier.height(if (big) 7.dp else 6.dp))
        Box(
            Modifier.width(18.dp).height(3.dp).clip(RoundedCornerShape(2.dp))
                .background(if (active) Palette.Red else Color.Transparent),
        )
    }
}

@Composable
private fun SceneButton(glyph: String, label: String, modifier: Modifier, red: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.5.dp, Palette.Ink.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .tap(label, onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(glyph, 18.dp, tint = if (red) Palette.Red else Palette.Ink)
        Spacer(Modifier.width(8.dp))
        Txt(label, 13.5.sp, weight = FontWeight.Bold)
    }
}

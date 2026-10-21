package br.joao.launcher.ui

import androidx.compose.foundation.background
import kotlin.math.roundToInt
import br.joao.launcher.data.EchoAlarm
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.ColumnScope
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.joao.launcher.data.CasaState
import br.joao.launcher.data.TvState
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
    /** Temperatura escolhida na régua (17 a 30). */
    val acTemp: (Int) -> Unit,
    /** Despertadores do Echo (3.3). */
    val alarmAdd: () -> Unit,
    val alarmEdit: (EchoAlarm) -> Unit,
    val alarmDelete: (EchoAlarm) -> Unit,
    val alarmToggle: (EchoAlarm) -> Unit,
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

// ------------------------------------------------------------------ painel Casa (3.3)

/** Telas do painel Casa: o painel com os blocos e uma tela para cada aparelho. */
private enum class CasaPage { HUB, AR, LUZ, MUSICA, ALARMES, TV }

/**
 * Painel Casa: sobe de baixo ao tocar no widget. Mostra um bloco por aparelho (estado + ação rápida);
 * tocar no bloco abre a tela daquele aparelho, e a seta (ou o voltar) retorna ao painel.
 */
@Composable
fun CasaSheet(casa: CasaState?, phone: NowPlaying?, actions: CasaActions, tv: TvState, tvActions: TvActions) {
    var page by remember { mutableStateOf(CasaPage.HUB) }
    BackHandler(enabled = page != CasaPage.HUB) { page = CasaPage.HUB }
    val back = { page = CasaPage.HUB }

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
            // A TV não depende do Echo: abre mesmo com o Echo fora da rede
            if (page == CasaPage.TV) {
                TvPage(tv, tvActions, back)
            } else if (casa == null || casa.pairing || page == CasaPage.HUB) {
                Hub(casa, phone, actions, tv, tvActions) { page = it }
            } else {
                when (page) {
                    CasaPage.AR -> AcPage(casa, actions, back)
                    CasaPage.LUZ -> LightPage(back)
                    CasaPage.MUSICA -> MusicPage(casa, phone, actions, back)
                    CasaPage.ALARMES -> AlarmsPage(casa, actions, back)
                    CasaPage.HUB, CasaPage.TV -> {}
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Hub(casa: CasaState?, phone: NowPlaying?, actions: CasaActions, tv: TvState, tvActions: TvActions, open: (CasaPage) -> Unit) {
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

    if (casa == null) {
        Notice(
            "Não encontrei o Echo na rede",
            "O controle funciona no Wi-Fi de casa, com o Echo ligado. " +
                "Se continuar assim, digite o IP do Echo em Gaveta › Mais opções › Endereço do Echo.",
        )
        // A TV funciona sem o Echo
        Spacer(Modifier.height(16.dp))
        TvTile(tv, tvActions, Modifier.fillMaxWidth()) { open(CasaPage.TV) }
    } else if (casa.pairing) {
        Notice(
            "Permita este celular no Echo",
            "Apareceu um aviso na tela do Echo: toque em Permitir. Só precisa fazer isso uma vez. " +
                "Se o aviso sumiu, feche e abra este painel de novo.",
        )
    } else {
            if (phone != null && phone.playing && phone.title.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                PhoneStrip(phone, actions.sendToEcho)
            }
            Spacer(Modifier.height(16.dp))
            val gap = 10.dp
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Tile(
                    "snow", "AR", Modifier.weight(1f),
                    big = if (!casa.acConfigured) "—" else if (casa.acOn) "${casa.acTarget}°" else "Desligado",
                    sub = when {
                        !casa.acConfigured -> "Não configurado"
                        casa.acOn && casa.acOffAt.isNotBlank() -> "${casa.acModeLabel} · até ${casa.acOffAt}"
                        casa.acOn -> casa.acModeLabel
                        else -> casa.acRoom?.let { "Quarto $it °C" } ?: ""
                    },
                    action = { PowerDot(casa.acOn, "Liga ou desliga o ar", actions.acPower) },
                    onOpen = { open(CasaPage.AR) },
                )
                Tile(
                    "bulb", "LUZ", Modifier.weight(1f).alpha(0.55f),
                    big = "Em breve", sub = "Falta a lâmpada",
                    action = { PowerDot(false, "Liga ou desliga a luz", null) },
                    onOpen = { open(CasaPage.LUZ) },
                )
            }
            Spacer(Modifier.height(gap))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Tile(
                    "speaker", "MÚSICA", Modifier.weight(1f),
                    big = if (casa.musicActive) casa.musicTitle.ifBlank { "Sem título" } else "Nada tocando",
                    sub = if (casa.musicActive) casa.musicArtist + (if (casa.musicPlaying) " · tocando" else " · pausada") else "Metrolist",
                    bigSmall = true,
                    action = {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).border(1.5.dp, Palette.Ink, CircleShape)
                                .tap("Tocar ou pausar no Echo", actions.musicToggle),
                            contentAlignment = Alignment.Center,
                        ) { Glyph(if (casa.musicPlaying) "pause" else "play", 18.dp) }
                    },
                    onOpen = { open(CasaPage.MUSICA) },
                )
                TvTile(tv, tvActions, Modifier.weight(1f)) { open(CasaPage.TV) }
            }
            Spacer(Modifier.height(gap))
            val timerOn = casa.timerState != "idle"
            Tile(
                "alarm", "DESPERTADOR E TIMER", Modifier.fillMaxWidth(), height = 112.dp,
                big = when {
                    casa.alarms == null -> "—"
                    casa.nextAlarmTime.isNotBlank() -> casa.nextAlarmTime
                    else -> "Nenhum"
                },
                sub = when {
                    casa.alarms == null -> "Atualize o Echo para ver os despertadores"
                    casa.nextAlarmTime.isNotBlank() -> "Próximo despertador · ${casa.nextAlarmWhen}"
                    else -> "Nenhum despertador ligado"
                },
                action = {
                    var now by remember { mutableLongStateOf(casa.timerLeftNow()) }
                    LaunchedEffect(casa) {
                        while (true) {
                            now = casa.timerLeftNow()
                            kotlinx.coroutines.delay(500)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Txt("TIMER", 10.5.sp, weight = FontWeight.SemiBold, color = Palette.InkMuted, letterSpacing = 1.sp)
                        Spacer(Modifier.height(2.dp))
                        Txt(
                            if (timerOn) formatLeft(now) else "—", 22.sp, family = Fonts.Display, weight = FontWeight.Black,
                            color = if (timerOn && casa.timerState == "running") Palette.Ink else Palette.InkMuted,
                        )
                    }
                },
                onOpen = { open(CasaPage.ALARMES) },
            )
    }

    Spacer(Modifier.weight(1f))
    Spacer(Modifier.height(18.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth().alpha(if (casa != null) 1f else 0.4f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SceneButton("moon", "Dormir", Modifier.weight(1f)) { if (casa != null) actions.sceneSleep() }
        SceneButton("power", "Desligar tudo", Modifier.weight(1f), red = true) { if (casa != null) actions.sceneOff() }
    }
}

/** Bloco da TV LG: ligada (e em qual entrada) ou desligada; o botão liga/desliga. */
@Composable
private fun TvTile(tv: TvState, tvActions: TvActions, modifier: Modifier, onOpen: () -> Unit) {
    Tile(
        "tv", "TV", modifier,
        big = if (tv.lgOn) "Ligada" else if (tv.lgStarting) "Ligando…" else "Desligada",
        sub = when {
            tv.lgWaitingPermission -> "Aceite o aviso na TV"
            tv.lgOn -> tv.lgInputName.ifBlank { "TV LG" }
            else -> "Controle remoto"
        },
        bigSmall = false,
        action = { PowerDot(tv.lgOn, "Liga ou desliga a TV", tvActions.lgPower) },
        onOpen = onOpen,
    )
}

@Composable
private fun Notice(title: String, text: String) {
    Spacer(Modifier.height(18.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
    Spacer(Modifier.height(14.dp))
    Txt(title, 16.sp, weight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    Txt(text, 12.5.sp, color = Palette.InkMuted)
}

/** Bloco do painel: nome em cima, estado embaixo e uma ação rápida no canto. Tocar no bloco abre a tela. */
@Composable
private fun Tile(
    glyph: String,
    label: String,
    modifier: Modifier,
    big: String,
    sub: String,
    height: Dp = 132.dp,
    bigSmall: Boolean = false,
    action: @Composable () -> Unit,
    onOpen: () -> Unit,
) {
    Column(
        modifier
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.Ink.copy(alpha = 0.05f))
            .border(1.dp, Palette.Ink.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
            .tap("Abrir $label", onOpen)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(glyph, 18.dp)
            Spacer(Modifier.width(7.dp))
            Txt(label, TechLabel, family = Fonts.Tech, weight = FontWeight.SemiBold, color = Palette.InkMuted, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Glyph("chev", 13.dp, tint = Palette.Ink.copy(alpha = 0.45f))
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (bigSmall) Txt(big, 15.sp, weight = FontWeight.ExtraBold, maxLines = 2, lineHeight = 18.sp)
                else Txt(big, 30.sp, family = Fonts.Display, weight = FontWeight.Black, lineHeight = 30.sp, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Txt(sub, 11.5.sp, color = Palette.InkSoft, maxLines = 1)
            }
            Spacer(Modifier.width(8.dp))
            action()
        }
    }
}

/** Botão redondo de liga/desliga dos blocos (vermelho quando ligado). Sem ação: só desenho apagado. */
@Composable
private fun PowerDot(on: Boolean, label: String, onClick: (() -> Unit)?) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .then(if (on) Modifier.background(Palette.Red) else Modifier.border(1.5.dp, Palette.Ink.copy(alpha = 0.5f), CircleShape))
            .then(if (onClick != null) Modifier.tap(label, onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Glyph("power", 18.dp, tint = if (on) Palette.Night else Palette.Ink) }
}

/** Cabeçalho das telas: seta que volta ao painel, título e um botão opcional à direita. */
@Composable
internal fun PageHeader(title: String, sub: String, onBack: () -> Unit, right: @Composable () -> Unit = {}) {
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp, 48.dp).tap("Voltar ao painel Casa", onBack), contentAlignment = Alignment.CenterStart) { Glyph("back", 24.dp) }
        Column(Modifier.weight(1f)) {
            Txt(title, 26.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 0.5.sp, lineHeight = 26.sp, maxLines = 1)
            Spacer(Modifier.height(3.dp))
            Txt(sub, 12.sp, color = Palette.InkMuted, maxLines = 1)
        }
        right()
    }
}

// ------------------------------------------------------------------ tela do ar

@Composable
private fun ColumnScope.AcPage(casa: CasaState, actions: CasaActions, onBack: () -> Unit) {
    PageHeader("Ar-condicionado", casa.acRoom?.let { "Quarto $it °C · Elgin" } ?: "Elgin", onBack) {
        Box(
            Modifier.size(52.dp).clip(CircleShape)
                .then(if (casa.acOn) Modifier.background(Palette.Red) else Modifier.border(1.5.dp, Palette.Ink.copy(alpha = 0.5f), CircleShape))
                .tap("Liga ou desliga o ar", actions.acPower),
            contentAlignment = Alignment.Center,
        ) { Glyph("power", 22.dp, tint = if (casa.acOn) Palette.Night else Palette.Ink) }
    }
    if (!casa.acConfigured) {
        Notice("Ar não configurado no Echo", "Falta o devices.json no Echo (veja o README).")
        return
    }
    Spacer(Modifier.height(30.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BigRound("minus", "Diminuir temperatura", actions.acMinus)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(
                "${casa.acTarget}°", 104.sp, family = Fonts.Display, weight = FontWeight.Black, lineHeight = 100.sp,
                letterSpacing = (-3).sp, color = if (casa.acOn) Palette.Ink else Palette.Ink.copy(alpha = 0.4f),
            )
            Txt(if (casa.acOn) "${casa.acModeLabel} · ventilação ${casa.acFanLabel.lowercase()}" else "Desligado", 13.sp, color = Palette.InkSoft)
        }
        BigRound("plus", "Aumentar temperatura", actions.acPlus)
    }
    Spacer(Modifier.height(22.dp))
    // Régua de 17 a 30: tocar ou arrastar escolhe a temperatura
    TempRuler(casa.acTarget, casa.acOn, actions.acTemp)
    Spacer(Modifier.height(22.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
    Spacer(Modifier.height(14.dp))
    val off = casa.acOn && casa.acOffAt.isNotBlank()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OptionTile("Modo", casa.acModeLabel, false, Modifier.weight(1f), actions.acMode)
        OptionTile("Dormir", if (casa.acSleep) "Ligado" else "Desligado", casa.acSleep, Modifier.weight(1f), actions.acSleep)
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OptionTile("Turbo", if (casa.acTurbo) "Ligado" else "Desligado", casa.acTurbo, Modifier.weight(1f), actions.acTurbo)
        OptionTile("Desligar sozinho", if (off) "Às ${casa.acOffAt}" else "Não", off, Modifier.weight(1f), actions.acOff)
    }
    Spacer(Modifier.weight(1f))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(Palette.Red))
        Spacer(Modifier.width(8.dp))
        Txt(if (off) "Desliga sozinho às ${casa.acOffAt}" else "Atualiza sozinho a cada poucos segundos", 12.sp, color = Palette.InkMuted)
    }
}

@Composable
private fun BigRound(glyph: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(60.dp).clip(CircleShape).border(1.5.dp, Palette.Ink.copy(alpha = 0.5f), CircleShape).tap(label, onClick),
        contentAlignment = Alignment.Center,
    ) { Glyph(glyph, 24.dp) }
}

@Composable
private fun OptionTile(label: String, value: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .height(76.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Palette.Ink.copy(alpha = 0.05f))
            .border(if (active) 1.5.dp else 1.dp, if (active) Palette.Red else Palette.Ink.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
            .tap("$label: $value", onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Txt(label, 12.sp, weight = FontWeight.SemiBold, color = Palette.InkMuted)
        Txt(value, 16.sp, weight = FontWeight.ExtraBold, maxLines = 1)
    }
}

@Composable
private fun TempRuler(target: Int, on: Boolean, onChange: (Int) -> Unit) {
    var dragging by remember { mutableFloatStateOf(-1f) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(28.dp)) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val trackW = maxWidth
        fun toTemp(f: Float) = (17 + (f * 13)).roundToInt().coerceIn(17, 30)
        // O Echo pode mandar valores fora de 17–30 (ventilar, desumidificar, ar ainda sem resposta): a régua fica sempre dentro
        val frac = (if (dragging >= 0f) (toTemp(dragging) - 17) / 13f else (target - 17) / 13f).coerceIn(0f, 1f)
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(widthPx) { detectTapGestures { pos -> onChange(toTemp(pos.x / widthPx)) } }
                .pointerInput(widthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { pos -> dragging = (pos.x / widthPx).coerceIn(0f, 1f) },
                        onDragEnd = { onChange(toTemp(dragging)); dragging = -1f },
                        onDragCancel = { dragging = -1f },
                        onHorizontalDrag = { change, _ -> dragging = (change.position.x / widthPx).coerceIn(0f, 1f) },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0x38F4F6F8)))
            Box(Modifier.fillMaxWidth(frac).height(2.dp).background(if (on) Palette.Red else Palette.Ink.copy(alpha = 0.4f)))
            Box(Modifier.padding(start = (trackW - 24.dp) * frac).size(24.dp).clip(CircleShape).background(Palette.Ink))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Txt("17°", 11.sp, color = Palette.InkMuted, modifier = Modifier.weight(1f))
        if (dragging >= 0f) Txt("${(17 + (dragging * 13)).roundToInt().coerceIn(17, 30)}°", 11.sp, weight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        Txt("30°", 11.sp, color = Palette.InkMuted)
    }
}

// ------------------------------------------------------------------ tela da luz

@Composable
private fun ColumnScope.LightPage(onBack: () -> Unit) {
    PageHeader("Luz", "Luz do quarto", onBack)
    Notice(
        "A luz entra quando a lâmpada chegar",
        "O painel da luz (brilho, tom de branco, vermelho e cores) já está desenhado. " +
            "Assim que a lâmpada estiver no Smart Life, ela aparece aqui.",
    )
    Spacer(Modifier.weight(1f))
}

// ------------------------------------------------------------------ tela da música

@Composable
private fun ColumnScope.MusicPage(casa: CasaState, phone: NowPlaying?, actions: CasaActions, onBack: () -> Unit) {
    PageHeader("Música no Echo", if (casa.musicActive) (if (casa.musicPlaying) "Metrolist · tocando" else "Metrolist · pausada") else "Metrolist", onBack)
    if (phone != null && phone.playing && phone.title.isNotBlank()) {
        Spacer(Modifier.height(18.dp))
        PhoneStrip(phone, actions.sendToEcho)
    }
    Spacer(Modifier.height(26.dp))
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Capa da música (do YouTube); sem capa, o desenho da caixa de som
        var cover by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
        LaunchedEffect(casa.musicId) { cover = br.joao.launcher.data.Cover.load(casa.musicId) }
        Box(
            Modifier.size(220.dp).clip(RoundedCornerShape(24.dp)).background(Palette.Ink.copy(alpha = 0.06f))
                .border(1.dp, Palette.Ink.copy(alpha = 0.1f), RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = cover
            if (bmp != null && casa.musicActive) {
                androidx.compose.foundation.Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Capa de ${casa.musicTitle}",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Glyph("speaker", 60.dp, tint = Palette.Ink.copy(alpha = 0.5f))
            }
        }
        Spacer(Modifier.height(18.dp))
        Txt(if (casa.musicActive) casa.musicTitle.ifBlank { "Sem título" } else "Nada tocando no Echo", 22.sp, weight = FontWeight.ExtraBold, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Txt(casa.musicArtist, 14.sp, color = Palette.InkSoft, maxLines = 1)
    }
    Spacer(Modifier.height(20.dp))
    // Barra de tempo: anda sozinha entre as leituras do Echo
    var pos by remember { mutableLongStateOf(casa.musicPositionMs) }
    LaunchedEffect(casa) {
        while (true) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - casa.readAt
            pos = if (casa.musicPlaying) casa.musicPositionMs + elapsed else casa.musicPositionMs
            if (casa.musicDurationMs > 0) pos = pos.coerceAtMost(casa.musicDurationMs)
            kotlinx.coroutines.delay(500)
        }
    }
    val dur = casa.musicDurationMs
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt(formatClock(pos), 11.sp, color = Palette.InkMuted)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(2.dp).background(Color(0x38F4F6F8))) {
            Box(Modifier.fillMaxWidth(if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f).height(2.dp).background(Palette.Red))
        }
        Spacer(Modifier.width(10.dp))
        Txt(if (dur > 0) formatClock(dur) else "--:--", 11.sp, color = Palette.InkMuted)
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).tap("Anterior", actions.musicPrev), contentAlignment = Alignment.Center) { Glyph("prev", 26.dp) }
        Spacer(Modifier.width(28.dp))
        Box(
            Modifier.size(72.dp).clip(CircleShape).border(1.5.dp, Palette.Ink, CircleShape).tap("Tocar ou pausar", actions.musicToggle),
            contentAlignment = Alignment.Center,
        ) { Glyph(if (casa.musicPlaying) "pause" else "play", 28.dp) }
        Spacer(Modifier.width(28.dp))
        Box(Modifier.size(52.dp).tap("Próxima", actions.musicNext), contentAlignment = Alignment.Center) { Glyph("next", 26.dp) }
    }
    Spacer(Modifier.weight(1f))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Rule))
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Glyph("vol", 20.dp)
        Spacer(Modifier.width(12.dp))
        VolumeBar(casa.volume, actions.volume, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Txt("Echo ${casa.volume}%", 12.sp, weight = FontWeight.Bold, modifier = Modifier.width(70.dp))
    }
    Spacer(Modifier.height(8.dp))
    Txt("Playlist ou álbum: compartilhe no YouTube Music › Tocar no Echo", 11.5.sp, color = Palette.InkMuted)
}

private fun formatClock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

// ------------------------------------------------------------------ tela de despertador e timer

@Composable
private fun ColumnScope.AlarmsPage(casa: CasaState, actions: CasaActions, onBack: () -> Unit) {
    PageHeader("Despertador e timer", "Os mesmos do Echo: o que mudar aqui muda lá", onBack)
    Spacer(Modifier.height(20.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Glyph("alarm", 18.dp)
        Spacer(Modifier.width(8.dp))
        Txt("DESPERTADORES", TechLabel, family = Fonts.Tech, weight = FontWeight.SemiBold, color = Palette.InkMuted, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
        if (casa.alarms != null) {
            Row(
                Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).border(1.5.dp, Palette.Ink.copy(alpha = 0.35f), RoundedCornerShape(17.dp))
                    .tap("Novo despertador", actions.alarmAdd).padding(start = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph("plus", 16.dp)
                Spacer(Modifier.width(4.dp))
                Txt("Novo", 12.5.sp, weight = FontWeight.Bold)
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    val alarms = casa.alarms
    when {
        alarms == null -> Txt("Atualize o Echo para mexer nos despertadores pelo celular.", 13.sp, color = Palette.InkMuted, modifier = Modifier.padding(vertical = 12.dp))
        alarms.isEmpty() -> Txt("Nenhum despertador. Toque em Novo para criar.", 13.sp, color = Palette.InkMuted, modifier = Modifier.padding(vertical = 12.dp))
        else -> Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            alarms.forEach { a -> AlarmRow(a, actions) }
        }
    }
    Spacer(Modifier.height(6.dp))
    TimerSection(casa, actions)
    Spacer(Modifier.weight(1f))
}

@Composable
private fun AlarmRow(a: EchoAlarm, actions: CasaActions) {
    Row(
        Modifier
            .fillMaxWidth()
            .pointerInput(a.id) {
                detectTapGestures(onTap = { actions.alarmEdit(a) }, onLongPress = { actions.alarmDelete(a) })
            }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).alpha(if (a.enabled) 1f else 0.45f)) {
            Txt(a.time, 34.sp, family = Fonts.Display, weight = FontWeight.Black, lineHeight = 34.sp, letterSpacing = (-0.5).sp)
            Spacer(Modifier.height(2.dp))
            Txt(a.daysText, 12.sp, color = Palette.InkSoft)
        }
        // Chave liga/desliga
        Box(Modifier.size(52.dp, 44.dp).tap("Ligar ou desligar o despertador das ${a.time}") { actions.alarmToggle(a) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(44.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(if (a.enabled) Palette.Red else Color(0x38F4F6F8))) {
                Box(
                    Modifier.padding(start = if (a.enabled) 21.dp else 3.dp, top = 3.dp).size(20.dp).clip(CircleShape).background(Palette.Ink),
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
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
    SectionLabel("timer", "TIMER")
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
        val frac = (if (dragging >= 0f) dragging else value / 100f).coerceIn(0f, 1f)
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

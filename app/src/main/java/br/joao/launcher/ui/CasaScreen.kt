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
import androidx.compose.ui.draw.rotate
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
    /** Manda o Echo abrir o Spotify e voltar para a tela inicial (4.3). */
    val musicWake: () -> Unit,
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
    // Faixa branca (modelo 4): título e os três itens lado a lado.
    // Toque abre o cartão; toque longo apaga a tela do Echo (modo noturno, 3.2)
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .clip(shape)
            .background(Palette.Card)
            .alpha(if (home) 1f else 0.6f)
            .semantics { contentDescription = "Casa: ar e música. Toque longo: apaga ou acende a tela do Echo" }
            .pointerInput(Unit) { detectTapGestures(onTap = { onOpen() }, onLongPress = { onNight() }) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt("CASA", 10.5.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, color = Palette.InkMuted, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (home) Palette.Red else Palette.Ink.copy(alpha = 0.35f)))
            Spacer(Modifier.width(5.dp))
            Txt(if (casa?.pairing == true) "Permitir no Echo" else if (casa?.night == true) "Echo apagado" else if (home) "Echo" else "Fora de casa", 10.5.sp, weight = FontWeight.Bold, color = Palette.InkMuted)
        }
        Spacer(Modifier.height(10.dp))
        val acText = when {
            casa == null -> "—"
            !casa.acConfigured -> "—"
            casa.acOn -> "${casa.acTarget}° ${casa.acModeLabel}"
            else -> "Desligado"
        }
        val playing = casa?.musicPlaying == true
        // Só a música do Echo; a do celular fica no player da tela inicial.
        // 4.3: a lâmpada saiu do projeto, então sobraram o ar e a música.
        val musicText = when {
            playing -> "tocando"
            casa?.spotifyOpening == true -> "abrindo…"
            casa?.musicActive == true -> "parada"
            casa?.spotifyInstalled == true -> "Spotify fechado"
            else -> "parada"
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FaixaItem("snow", acText, big = casa?.acOn == true, color = if (casa?.acOn == true) Palette.Ink else Palette.InkMuted, modifier = Modifier.weight(1f))
            FaixaItem("speaker", musicText, color = if (playing) Palette.RedText else Palette.InkMuted, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun FaixaItem(glyph: String, value: String, color: Color, modifier: Modifier = Modifier, big: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Glyph(glyph, 19.dp)
        Spacer(Modifier.width(7.dp))
        if (big) {
            Txt(value, 14.sp, family = Fonts.Display, weight = FontWeight.ExtraBold, color = color, maxLines = 1)
        } else {
            Txt(value, 11.5.sp, weight = FontWeight.ExtraBold, color = color, maxLines = 1)
        }
    }
}

// ------------------------------------------------------------------ cartão Casa

// ------------------------------------------------------------------ painel Casa (3.3)

/** Telas do painel Casa: o painel com os blocos e uma tela para cada aparelho. */
private enum class CasaPage { HUB, AR, ALARMES, TV }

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
            .background(Color(0x66121417))
            .pointerInput(Unit) { detectTapGestures { actions.close() } },
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(top = 54.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Palette.Panel)
                .border(1.dp, Color(0x14121417), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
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
        // Painel em cartões inteiros, um embaixo do outro: ar, TV, música e timer.
        // 4.3: a lâmpada saiu do projeto e a música voltou, agora para acordar o Spotify do Echo.
        Spacer(Modifier.height(16.dp))
        val gap = 10.dp
        val alto = 118.dp
        Tile(
            "snow", "AR", Modifier.fillMaxWidth(), height = alto,
            big = if (!casa.acConfigured) "—" else if (casa.acOn) "${casa.acTarget}°" else "Desligado",
            sub = when {
                !casa.acConfigured -> "Não configurado"
                casa.acOn && casa.acOffAt.isNotBlank() -> "${casa.acModeLabel} · desliga às ${casa.acOffAt}"
                casa.acOn -> casa.acModeLabel
                else -> casa.acRoom?.let { "Quarto $it °C" } ?: ""
            },
            overlay = if (casa.acConfigured && casa.acOn) ({ AcCardWind() }) else null,
            action = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // −/+ direto no cartão, sem abrir a tela do ar (só com o ar ligado)
                    if (casa.acConfigured && casa.acOn) {
                        SoftRound("minus", "Diminuir a temperatura", actions.acMinus)
                        Spacer(Modifier.width(8.dp))
                        SoftRound("plus", "Aumentar a temperatura", actions.acPlus)
                        Spacer(Modifier.width(8.dp))
                    }
                    PowerDot(casa.acOn, "Liga ou desliga o ar", actions.acPower)
                }
            },
            onOpen = { open(CasaPage.AR) },
        )
        Spacer(Modifier.height(gap))
        TvTile(tv, tvActions, Modifier.fillMaxWidth(), alto) { open(CasaPage.TV) }
        Spacer(Modifier.height(gap))
        MusicTile(casa, actions, Modifier.fillMaxWidth(), alto)
        Spacer(Modifier.height(gap))
        val timerOn = casa.timerState != "idle"
        Tile(
            "alarm", "DESPERTADOR E TIMER", Modifier.fillMaxWidth(), height = alto,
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
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14121417)))
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth().alpha(if (casa != null) 1f else 0.4f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SceneButton("moon", "Dormir", Modifier.weight(1f)) { if (casa != null) actions.sceneSleep() }
        SceneButton("power", "Desligar tudo", Modifier.weight(1f), red = true) { if (casa != null) actions.sceneOff() }
    }
}

/** Bloco da TV LG: ligada (e em qual entrada) ou desligada; o botão liga/desliga. */
@Composable
private fun TvTile(tv: TvState, tvActions: TvActions, modifier: Modifier, height: Dp = 132.dp, onOpen: () -> Unit) {
    Tile(
        "tv", "TV", modifier, height = height,
        big = if (tv.lgOn) "Ligada" else if (tv.lgStarting) "Ligando…" else "Desligada",
        sub = when {
            tv.lgWaitingPermission -> "Aceite o aviso na TV"
            tv.lgOn -> tv.lgInputName.ifBlank { "TV LG" }
            else -> "Controle remoto"
        },
        bigSmall = false,
        overlay = if (tv.lgOn) ({ TvCardSheen() }) else null,
        action = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // abre direto o controle remoto
                Row(
                    Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(Palette.Ink.copy(alpha = 0.07f))
                        .tap("Abrir o controle da TV", onOpen).padding(start = 10.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph("remote", 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Txt("Controle", 13.sp, weight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.width(8.dp))
                PowerDot(tv.lgOn, "Liga ou desliga a TV", tvActions.lgPower)
            }
        },
        onOpen = onOpen,
    )
}

/**
 * Bloco da música do Echo (4.3). O Echo tem 1 GB de memória, então o Android fecha o Spotify
 * depois de um tempo parado — e sem ele de pé o Echo não aparece na lista de caixas de som do
 * celular. O bloco tem três estados:
 *
 *  - **Spotify fechado**: botão "Acordar", que manda o Echo abrir o Spotify e voltar sozinho
 *    para a tela inicial. Depois é só escolher o Echo no Spotify do celular.
 *  - **abrindo…**: enquanto o Echo abre (uns 2 s, no máximo 12).
 *  - **pronto**: mostra o que está tocando, com pausar/continuar.
 *
 * Se o Spotify não estiver instalado no Echo, o bloco só mostra a música, sem o botão.
 */
@Composable
private fun MusicTile(casa: CasaState, actions: CasaActions, modifier: Modifier, height: Dp) {
    val abrindo = casa.spotifyOpening
    val ativo = casa.musicActive
    val fechado = !abrindo && !ativo && casa.spotifyInstalled && !casa.spotifyAlive

    Column(
        modifier
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(if (fechado) Palette.Red.copy(alpha = 0.05f) else Palette.Ink.copy(alpha = 0.05f))
            .border(
                1.dp,
                if (fechado) Palette.Red.copy(alpha = 0.28f) else Palette.Ink.copy(alpha = 0.1f),
                RoundedCornerShape(20.dp),
            )
            .then(if (fechado) Modifier.tap("Acordar o Spotify no Echo", actions.musicWake) else Modifier)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph("music", 18.dp)
            Spacer(Modifier.width(7.dp))
            Txt("MÚSICA NO ECHO", TechLabel, family = Fonts.Tech, weight = FontWeight.SemiBold, color = Palette.InkMuted, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f), maxLines = 1)
            when {
                abrindo -> Txt("abrindo…", 11.sp, weight = FontWeight.ExtraBold, color = Palette.RedText)
                fechado -> Txt("Spotify fechado", 11.sp, weight = FontWeight.ExtraBold, color = Palette.InkMuted)
                ativo || casa.spotifyAlive -> Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ativo) {
                        Equalizer(Palette.Green)
                        Spacer(Modifier.width(6.dp))
                    }
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Palette.Green))
                    Spacer(Modifier.width(5.dp))
                    Txt("pronto", 11.sp, weight = FontWeight.ExtraBold, color = Palette.Green)
                }
                else -> Txt("sem música", 11.sp, weight = FontWeight.ExtraBold, color = Palette.InkMuted)
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                val titulo = when {
                    abrindo -> "Abrindo no Echo"
                    fechado -> "Acordar o Echo"
                    ativo -> casa.musicTitle.ifBlank { "Tocando no Echo" }
                    else -> "Nada tocando"
                }
                Txt(titulo, 15.sp, weight = FontWeight.ExtraBold, maxLines = 1, lineHeight = 18.sp)
                Spacer(Modifier.height(if (abrindo) 7.dp else 4.dp))
                if (abrindo) {
                    // Barra que anda enquanto o Echo abre o Spotify (ele desiste em 12 s)
                    var parte by remember { mutableFloatStateOf(0.08f) }
                    LaunchedEffect(Unit) {
                        while (parte < 0.95f) {
                            kotlinx.coroutines.delay(300)
                            parte += 0.022f
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Track)) {
                        Box(Modifier.fillMaxWidth(parte).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Red))
                    }
                    Spacer(Modifier.height(5.dp))
                } else {
                    val sub = when {
                        fechado -> "Depois escolha o Echo no Spotify"
                        ativo -> listOf(casa.musicArtist, if (casa.musicPlaying) "tocando no Echo" else "pausada").filter { it.isNotBlank() }.joinToString(" · ")
                        casa.spotifyAlive -> "O Spotify está de pé no Echo"
                        else -> "Abra a música pelo celular ou pelo PC"
                    }
                    Txt(sub, 11.5.sp, color = Palette.InkSoft, maxLines = 1)
                }
            }
            Spacer(Modifier.width(8.dp))
            when {
                abrindo -> Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Palette.Ink.copy(alpha = 0.07f)),
                    contentAlignment = Alignment.Center,
                ) { Glyph("music", 18.dp, tint = Palette.InkMuted) }
                fechado -> Row(
                    Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Palette.Red)
                        .tap("Acordar o Spotify no Echo", actions.musicWake).padding(start = 14.dp, end = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph("play", 18.dp, tint = Palette.Night)
                    Spacer(Modifier.width(7.dp))
                    Txt("Acordar", 14.sp, weight = FontWeight.ExtraBold, color = Palette.Night)
                }
                else -> Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Palette.Ink)
                        .tap(if (casa.musicPlaying) "Pausar a música" else "Continuar a música", actions.musicToggle),
                    contentAlignment = Alignment.Center,
                ) { Glyph(if (casa.musicPlaying) "pause" else "play", 18.dp, tint = Palette.Night) }
            }
        }
    }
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
    overlay: (@Composable () -> Unit)? = null,
    action: @Composable () -> Unit,
    onOpen: () -> Unit,
) {
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.Ink.copy(alpha = 0.05f))
            .border(1.dp, Palette.Ink.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
            .tap("Abrir $label", onOpen),
    ) {
        if (overlay != null) overlay()
        Column(
            Modifier.fillMaxSize().padding(14.dp),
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
}

/** Botão redondo claro dos cartões (−/+ do ar). */
@Composable
private fun SoftRound(glyph: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Palette.Ink.copy(alpha = 0.07f)).tap(label, onClick),
        contentAlignment = Alignment.Center,
    ) { Glyph(glyph, 18.dp) }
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
    if (casa.acOn) {
        AcBlow(Modifier.fillMaxWidth())
        Spacer(Modifier.weight(1f))
    }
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
            Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0x38121417)))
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
        Box(Modifier.rotate(bellWobble(casa.nextAlarmTime.isNotBlank()))) { Glyph("alarm", 18.dp) }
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
    if (casa.nextAlarmTime.isNotBlank()) {
        RingingAlarmClock(Modifier.fillMaxWidth())
        Spacer(Modifier.weight(1f))
    }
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
            Box(Modifier.size(44.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(if (a.enabled) Palette.Red else Color(0x38121417))) {
                Box(
                    Modifier.padding(start = if (a.enabled) 21.dp else 3.dp, top = 3.dp).size(20.dp).clip(CircleShape).background(Palette.Ink),
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14121417)))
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
    val frac = if (casa.timerTotalMs > 0) (now.toFloat() / casa.timerTotalMs).coerceIn(0f, 1f) else 0f
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
            TimerRing(frac, paused, Palette.Red, Palette.Track, Modifier.fillMaxSize())
            Txt(
                formatLeft(now), 19.sp, family = Fonts.Display, weight = FontWeight.Black,
                lineHeight = 19.sp, color = if (paused) Palette.Ink.copy(alpha = 0.55f) else Palette.Ink, maxLines = 1,
            )
        }
        if (paused) {
            Spacer(Modifier.width(10.dp))
            Txt("pausado", 12.sp, weight = FontWeight.SemiBold, color = Palette.InkMuted)
        }
        Spacer(Modifier.weight(1f))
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
            Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0x38121417)))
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

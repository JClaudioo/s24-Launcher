package br.joao.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.joao.launcher.data.AndroidTvRemote
import br.joao.launcher.data.TvState
import kotlin.math.abs

/** Ações do controle da TV (feitas no MainActivity). */
class TvActions(
    /** Conecta nas TVs (chamado de tempos em tempos enquanto a tela está aberta). */
    val ensure: () -> Unit,
    val lgPower: () -> Unit,
    /** Botões da LG: UP, DOWN, LEFT, RIGHT, ENTER, BACK, HOME, MENU. */
    val lgButton: (String) -> Unit,
    val lgVolUp: () -> Unit,
    val lgVolDown: () -> Unit,
    val lgMute: () -> Unit,
    val lgInput: (Int) -> Unit,
    val lgGame: () -> Unit,
    val lgKeyboard: () -> Unit,
    /** Teclas da TV box (códigos do Android). */
    val boxKey: (Int) -> Unit,
    val boxApp: (String) -> Unit,
    val boxPair: () -> Unit,
    val boxKeyboard: () -> Unit,
    /** Desligar a TV em X minutos (0 = cancela). */
    val sleep: (Int) -> Unit,
)

private enum class Dir { UP, DOWN, LEFT, RIGHT, OK }

private val BoxApps = listOf(
    "YouTube" to "com.google.android.youtube.tv",
    "Netflix" to "com.netflix.ninja",
    "Disney+" to "com.disney.disneyplus",
    "Globoplay" to "com.globo.globotv",
    "Stremio" to "com.stremio.one",
)

private val LgInputs = listOf(Triple("TV Box", 3, "HDMI 3"), Triple("PS5", 2, "HDMI 2"), Triple("Switch", 1, "HDMI 1"))

private val SleepSteps = listOf(0, 30, 60, 120)

@Composable
fun ColumnScope.TvPage(tv: TvState, a: TvActions, onBack: () -> Unit) {
    var dev by remember { mutableStateOf(if (tv.lgOn && tv.lgInput != 3 && tv.lgInput != 0) "lg" else "box") }
    var touch by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf("") }
    var sleepIdx by remember { mutableIntStateOf(0) }
    val isBox = dev == "box"

    // Mantém a conexão enquanto a tela está aberta
    LaunchedEffect(Unit) {
        while (true) {
            a.ensure()
            kotlinx.coroutines.delay(5000)
        }
    }
    LaunchedEffect(last) {
        if (last.isNotEmpty()) {
            kotlinx.coroutines.delay(1600)
            last = ""
        }
    }
    LaunchedEffect(tv.sleepAt) { if (tv.sleepAt == 0L) sleepIdx = 0 }

    val boxReady = tv.box == AndroidTvRemote.Status.READY
    val needsPair = isBox && (tv.box == AndroidTvRemote.Status.NEEDS_PAIRING || tv.box == AndroidTvRemote.Status.WAITING_CODE)
    val active = if (isBox) boxReady && tv.boxOn else tv.lgOn
    val status = if (isBox) {
        when (tv.box) {
            AndroidTvRemote.Status.OFF -> "Sem conexão · procurando na rede"
            AndroidTvRemote.Status.CONNECTING -> "Conectando…"
            AndroidTvRemote.Status.NEEDS_PAIRING -> "Falta parear com este celular"
            AndroidTvRemote.Status.WAITING_CODE -> "Digite o código que apareceu na TV"
            AndroidTvRemote.Status.READY -> if (tv.boxOn) "Conectada" else "Em espera"
        }
    } else {
        when {
            tv.lgWaitingPermission -> "Aceite o aviso na tela da TV"
            tv.lgOn -> "Ligada · " + tv.lgInputName.ifBlank { "TV LG" }
            else -> "Desligada"
        }
    }
    val name = if (isBox) "TV box" else "TV LG"
    fun sent(label: String) { last = label }

    fun press(d: Dir) {
        if (isBox) {
            a.boxKey(
                when (d) {
                    Dir.UP -> AndroidTvRemote.KEY_UP
                    Dir.DOWN -> AndroidTvRemote.KEY_DOWN
                    Dir.LEFT -> AndroidTvRemote.KEY_LEFT
                    Dir.RIGHT -> AndroidTvRemote.KEY_RIGHT
                    Dir.OK -> AndroidTvRemote.KEY_OK
                },
            )
        } else {
            a.lgButton(
                when (d) {
                    Dir.UP -> "UP"
                    Dir.DOWN -> "DOWN"
                    Dir.LEFT -> "LEFT"
                    Dir.RIGHT -> "RIGHT"
                    Dir.OK -> "ENTER"
                },
            )
        }
        sent(
            when (d) {
                Dir.UP -> "Cima"
                Dir.DOWN -> "Baixo"
                Dir.LEFT -> "Esquerda"
                Dir.RIGHT -> "Direita"
                Dir.OK -> "OK"
            },
        )
    }

    PageHeader("Controle", status, onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val on = if (isBox) boxReady && tv.boxOn else tv.lgOn
            Box(
                Modifier.size(52.dp).clip(CircleShape)
                    .then(if (on) Modifier.background(Palette.Red) else Modifier.border(1.5.dp, Palette.Ink.copy(alpha = 0.5f), CircleShape))
                    .tap("Liga ou desliga a $name") {
                        if (isBox) a.boxKey(AndroidTvRemote.KEY_POWER) else a.lgPower()
                        sent(if (on) "Desligar" else "Ligar")
                    },
                contentAlignment = Alignment.Center,
            ) { Glyph("power", 22.dp, tint = if (on) Palette.Night else Palette.Ink) }
        }
    }

    // Abas: TV box e TV LG
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x29FFFFFF)))
    Row(Modifier.fillMaxWidth()) {
        listOf("box" to "TV box", "lg" to "TV LG").forEach { (id, label) ->
            val sel = dev == id
            Column(
                Modifier.weight(1f).height(58.dp).tap("Controlar a $label") { dev = id; last = "" },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(Modifier.alpha(if (sel) 1f else 0.55f), verticalAlignment = Alignment.CenterVertically) {
                    Glyph(if (id == "box") "box" else "tv", 18.dp)
                    Spacer(Modifier.width(7.dp))
                    Txt(label, 13.5.sp, weight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.width(22.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (sel) Palette.Red else Color.Transparent))
            }
        }
    }

    // Setas ou touch
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Txt("NAVEGAÇÃO", 11.5.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, color = Palette.InkMuted, letterSpacing = 1.4.sp, modifier = Modifier.weight(1f))
        Row(Modifier.border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(15.dp)).padding(2.dp)) {
            listOf(false to "SETAS", true to "TOUCH").forEach { (t, label) ->
                val sel = touch == t
                Box(
                    Modifier.height(26.dp).clip(RoundedCornerShape(13.dp))
                        .background(if (sel) Palette.Ink else Color.Transparent)
                        .tap("Modo $label") { touch = t }
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(label, 11.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.2.sp, color = if (sel) Palette.Night else Palette.InkSoft)
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))

    val dim = if (active) 1f else 0.4f
    if (needsPair) {
        // Primeira vez: parear a TV box com este celular
        Column(
            Modifier.fillMaxWidth().height(224.dp).clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF121316)).border(1.5.dp, Palette.Ink.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Txt("Parear a TV box com este celular", 16.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Txt(
                tv.boxError ?: "Com a TV ligada na TV box, toque em Parear. Vai aparecer um código na TV: digite ele aqui. Só precisa uma vez.",
                12.5.sp, color = Palette.InkMuted,
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(Palette.Red)
                    .tap("Parear com a TV box", a.boxPair).padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center,
            ) { Txt("Parear", 14.sp, weight = FontWeight.ExtraBold, color = Palette.Night) }
        }
    } else if (!touch) {
        DPad(Modifier.align(Alignment.CenterHorizontally).alpha(dim), ::press)
    } else {
        TouchPad(Modifier.alpha(dim), ::press)
    }

    // Voltar, Início, Menu
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth().alpha(dim)) {
        listOf(Triple("back", "Voltar", 0), Triple("home", "Início", 1), Triple("menu", "Menu", 2)).forEach { (g, label, i) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).border(1.5.dp, Palette.Ink.copy(alpha = 0.3f), CircleShape).tap(label) {
                        if (isBox) {
                            a.boxKey(listOf(AndroidTvRemote.KEY_BACK, AndroidTvRemote.KEY_HOME, AndroidTvRemote.KEY_MENU)[i])
                        } else {
                            a.lgButton(listOf("BACK", "HOME", "MENU")[i])
                        }
                        sent(label)
                    },
                    contentAlignment = Alignment.Center,
                ) { Glyph(g, 22.dp) }
                Spacer(Modifier.height(6.dp))
                Txt(label, 11.sp, weight = FontWeight.SemiBold, color = Palette.InkMuted)
            }
        }
    }

    // Volume, mudo e (TV box) mídia ou (LG) modo jogo
    Spacer(Modifier.height(14.dp))
    val vol = if (isBox) tv.boxVolume else tv.lgVolume
    val muted = if (isBox) tv.boxMuted else tv.lgMuted
    Row(Modifier.fillMaxWidth().alpha(dim), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).border(1.5.dp, Palette.Ink.copy(alpha = 0.3f), RoundedCornerShape(27.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(46.dp, 50.dp).tap("Diminuir volume") {
                if (isBox) a.boxKey(AndroidTvRemote.KEY_VOL_DOWN) else a.lgVolDown()
                sent("Volume −")
            }, contentAlignment = Alignment.Center) { Glyph("minus", 20.dp) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt("VOL", 10.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = Palette.InkMuted)
                Txt(
                    if (muted) "MUDO" else if (vol >= 0) vol.toString() else "—", 17.sp, family = Fonts.Display, weight = FontWeight.ExtraBold,
                    color = if (muted) Palette.Red else Palette.Ink, maxLines = 1,
                )
            }
            Box(Modifier.size(46.dp, 50.dp).tap("Aumentar volume") {
                if (isBox) a.boxKey(AndroidTvRemote.KEY_VOL_UP) else a.lgVolUp()
                sent("Volume +")
            }, contentAlignment = Alignment.Center) { Glyph("plus", 20.dp) }
        }
        Box(
            Modifier.size(54.dp).clip(CircleShape)
                .then(if (muted) Modifier.background(Palette.Red) else Modifier.border(1.5.dp, Palette.Ink.copy(alpha = 0.3f), CircleShape))
                .tap(if (muted) "Ligar o som" else "Mudo") {
                    if (isBox) a.boxKey(AndroidTvRemote.KEY_MUTE) else a.lgMute()
                    sent(if (muted) "Som ligado" else "Mudo")
                },
            contentAlignment = Alignment.Center,
        ) { Glyph(if (muted) "mute" else "vol", 22.dp, tint = if (muted) Palette.Night else Palette.Ink, accent = if (muted) Palette.Night else Palette.Red) }
        if (isBox) {
            Row(
                Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).border(1.5.dp, Palette.Ink.copy(alpha = 0.3f), RoundedCornerShape(27.dp)),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(
                    Triple("rew10", "Voltar 10 s", AndroidTvRemote.KEY_REWIND),
                    Triple("playpause", "Tocar / pausar", AndroidTvRemote.KEY_PLAY_PAUSE),
                    Triple("fwd10", "Avançar 10 s", AndroidTvRemote.KEY_FORWARD),
                ).forEach { (g, label, key) ->
                    Box(Modifier.size(42.dp, 50.dp).tap(label) { a.boxKey(key); sent(label) }, contentAlignment = Alignment.Center) { Glyph(g, 21.dp) }
                }
            }
        } else {
            Row(
                Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp))
                    .then(if (tv.lgGame) Modifier.background(Palette.Red) else Modifier.border(1.5.dp, Palette.Ink.copy(alpha = 0.3f), RoundedCornerShape(27.dp)))
                    .tap("Modo jogo") { a.lgGame(); sent(if (tv.lgGame) "Modo jogo desligado" else "Modo jogo ligado") },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (tv.lgGame) Palette.Night else Palette.Ink
                Glyph("game", 20.dp, tint = fg, accent = if (tv.lgGame) Palette.Night else Palette.Red)
                Spacer(Modifier.width(8.dp))
                Column {
                    Txt("MODO JOGO", 10.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = fg)
                    Txt(if (tv.lgGame) "Ligado" else "Desligado", 12.5.sp, weight = FontWeight.Bold, color = fg)
                }
            }
        }
    }

    // Apps (TV box) ou entradas HDMI (LG)
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x29FFFFFF)))
    Spacer(Modifier.height(12.dp))
    Txt(if (isBox) "ABRIR NA TV BOX" else "ENTRADAS", 12.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = Palette.InkMuted)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).alpha(dim), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isBox) {
            BoxApps.forEach { (label, pkg) -> StripChip(label, null, false) { a.boxApp(pkg); sent("Abrir $label") } }
            StripChip("Todos os apps", null, false) { a.boxKey(AndroidTvRemote.KEY_ALL_APPS); sent("Todos os apps") }
        } else {
            LgInputs.forEach { (label, n, port) ->
                StripChip(label, port, tv.lgInput == n) { a.lgInput(n); sent("Entrada: $label") }
            }
        }
    }

    Spacer(Modifier.weight(1f))
    Spacer(Modifier.height(12.dp))
    // Teclado e desligar em…
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BottomButton("keyboard", "Teclado", false, Modifier.weight(1f)) {
            if (isBox) a.boxKeyboard() else a.lgKeyboard()
        }
        val sleepText = if (tv.sleepAt > 0) {
            "Desliga às " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(java.util.Date(tv.sleepAt))
        } else {
            "Desligar em…"
        }
        BottomButton("timer", sleepText, tv.sleepAt > 0, Modifier.weight(1f)) {
            sleepIdx = (sleepIdx + 1) % SleepSteps.size
            val min = SleepSteps[sleepIdx]
            a.sleep(min)
            sent(
                when (min) {
                    0 -> "Timer cancelado"
                    30 -> "Desliga em 30 min"
                    60 -> "Desliga em 1 hora"
                    else -> "Desliga em 2 horas"
                },
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    Txt(
        if (last.isNotEmpty()) "Enviado para $name: $last" else " ",
        12.sp, weight = FontWeight.SemiBold, color = Palette.InkMuted, maxLines = 1,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    )
}

/** Círculo com as quatro setas e o OK no meio. */
@Composable
private fun DPad(modifier: Modifier, press: (Dir) -> Unit) {
    Box(
        modifier.size(224.dp).clip(CircleShape).background(Color(0xFF121316))
            .border(1.5.dp, Palette.Ink.copy(alpha = 0.16f), CircleShape),
    ) {
        val btn = Modifier.size(62.dp)
        Box(btn.align(Alignment.TopCenter).padding(top = 2.dp).tap("Cima") { press(Dir.UP) }, contentAlignment = Alignment.Center) { Glyph("up", 26.dp) }
        Box(btn.align(Alignment.BottomCenter).tap("Baixo") { press(Dir.DOWN) }, contentAlignment = Alignment.Center) { Glyph("down", 26.dp) }
        Box(btn.align(Alignment.CenterStart).tap("Esquerda") { press(Dir.LEFT) }, contentAlignment = Alignment.Center) { Glyph("left", 26.dp) }
        Box(btn.align(Alignment.CenterEnd).tap("Direita") { press(Dir.RIGHT) }, contentAlignment = Alignment.Center) { Glyph("right", 26.dp) }
        Box(
            Modifier.align(Alignment.Center).size(90.dp).clip(CircleShape).border(1.5.dp, Palette.Ink, CircleShape).tap("OK") { press(Dir.OK) },
            contentAlignment = Alignment.Center,
        ) { Txt("OK", 24.sp, family = Fonts.Display, weight = FontWeight.Black, letterSpacing = 0.5.sp) }
    }
}

/** Área de toque: deslizar = setas (um passo a cada ~45 dp), tocar = OK. */
@Composable
private fun TouchPad(modifier: Modifier, press: (Dir) -> Unit) {
    val step = with(LocalDensity.current) { 45.dp.toPx() }
    Column(
        modifier.fillMaxWidth().height(224.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF121316))
            .border(1.5.dp, Palette.Ink.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
            .pointerInput(Unit) { detectTapGestures { press(Dir.OK) } }
            .pointerInput(step) {
                var dx = 0f
                var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDrag = { change, drag ->
                        change.consume()
                        dx += drag.x
                        dy += drag.y
                        if (abs(dx) >= step && abs(dx) >= abs(dy)) {
                            press(if (dx > 0) Dir.RIGHT else Dir.LEFT)
                            dx = 0f; dy = 0f
                        } else if (abs(dy) >= step) {
                            press(if (dy > 0) Dir.DOWN else Dir.UP)
                            dx = 0f; dy = 0f
                        }
                    },
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Txt("Deslize para mover · toque para OK", 13.sp, weight = FontWeight.SemiBold, color = Palette.InkSoft)
        Spacer(Modifier.height(6.dp))
        Txt("Cada deslizada anda um passo", 11.5.sp, color = Palette.InkMuted)
    }
}

@Composable
private fun StripChip(label: String, port: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
            .then(if (selected) Modifier.background(Palette.Red.copy(alpha = 0.16f)) else Modifier)
            .border(1.5.dp, if (selected) Palette.Red else Palette.Ink.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
            .tap(label, onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(label, 12.5.sp, weight = FontWeight.Bold, maxLines = 1)
        if (port != null) {
            Spacer(Modifier.width(6.dp))
            Txt(port, 10.sp, family = Fonts.Tech, weight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Palette.InkMuted)
        }
    }
}

@Composable
private fun BottomButton(glyph: String, label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(46.dp).clip(RoundedCornerShape(23.dp))
            .then(if (active) Modifier.background(Palette.Red.copy(alpha = 0.16f)) else Modifier)
            .border(1.5.dp, if (active) Palette.Red else Palette.Ink.copy(alpha = 0.3f), RoundedCornerShape(23.dp))
            .tap(label, onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(glyph, 18.dp)
        Spacer(Modifier.width(8.dp))
        Txt(label, 13.sp, weight = FontWeight.Bold, maxLines = 1)
    }
}


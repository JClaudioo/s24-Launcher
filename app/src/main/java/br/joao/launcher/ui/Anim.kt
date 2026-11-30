package br.joao.launcher.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private val Cold = Color(0xFF96C8FF)

/**
 * Ar-condicionado soprando (como na ilha do PC): o split na parede e o vento
 * descendo do louver em ondas. É só desenho animado; aparece quando o ar está ligado.
 */
@Composable
fun AcBlow(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ar")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2200, easing = LinearEasing)),
        label = "fase",
    )
    Canvas(modifier.fillMaxWidth().height(148.dp)) {
        val d = { v: Float -> v * density }
        val cx = size.width / 2f
        val unitW = d(250f).coerceAtMost(size.width - d(16f))
        val left = cx - unitW / 2f
        val top = d(6f)
        val unitH = d(44f)
        val r = d(13f)

        // corpo do split
        drawRoundRect(
            color = Color(0xFF121417).copy(alpha = 0.55f),
            topLeft = Offset(left, top),
            size = Size(unitW, unitH),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(width = d(2f)),
        )
        // linha do visor
        drawLine(
            Color(0xFF121417).copy(alpha = 0.3f),
            Offset(left + d(14f), top + d(16f)),
            Offset(left + unitW * 0.62f, top + d(16f)),
            d(2f), StrokeCap.Round,
        )
        // LED vermelho
        drawCircle(Color(0xFFE0352C), d(3.5f), Offset(left + unitW - d(24f), top + d(16f)))
        // louver (a saída de ar)
        drawLine(
            Cold.copy(alpha = 0.7f),
            Offset(left + d(14f), top + unitH - d(4f)),
            Offset(left + unitW - d(14f), top + unitH - d(4f)),
            d(3.5f), StrokeCap.Round,
        )

        // vento: fluxos descendo, cada um defasado (um "sobe" enquanto o outro some)
        val n = 6
        val x0 = left + d(26f)
        val span = unitW - d(52f)
        val baseY = top + unitH + d(6f)
        val travel = d(26f)
        val stroke = Stroke(width = d(2f), cap = StrokeCap.Round)
        for (i in 0 until n) {
            val lp = (phase + i / n.toFloat()) % 1f
            val yOff = lp * travel
            val alpha = (1f - abs(lp - 0.45f) * 2f).coerceIn(0f, 1f) * 0.9f
            val x = x0 + span * (i / (n - 1f))
            val y = baseY + yOff
            val sway = d(7f)
            val seg = d(12f)
            val p = Path().apply {
                moveTo(x, y)
                quadraticBezierTo(x + sway, y + seg, x, y + seg * 2)
                quadraticBezierTo(x - sway, y + seg * 3, x, y + seg * 4)
            }
            drawPath(p, Cold.copy(alpha = alpha), style = stroke)
        }
    }
}

/** Equalizador: barrinhas subindo e descendo, só pra mostrar que a música está tocando. */
@Composable
fun Equalizer(color: Color, modifier: Modifier = Modifier, bars: Int = 4) {
    val transition = rememberInfiniteTransition(label = "eq")
    Row(
        modifier.height(14.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (i in 0 until bars) {
            val h by transition.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(durationMillis = 420 + i * 90, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "bar$i",
            )
            Box(
                Modifier.width(3.dp).height(14.dp * h).clip(RoundedCornerShape(2.dp)).background(color),
            )
        }
    }
}

// ----------------------------------------------------------------- cards do painel da Casa

/** Vento discreto no fundo do card de AR quando ligado (fica no lado direito, não briga com o número). */
@Composable
fun AcCardWind(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "arcard")
    val phase by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(durationMillis = 2600, easing = LinearEasing)), label = "fase",
    )
    Canvas(modifier.fillMaxSize()) {
        val n = 6
        val h = size.height
        val startX = size.width * 0.44f
        val span = size.width * 0.5f
        val stroke = Stroke(width = 2.4f * density, cap = StrokeCap.Round)
        for (i in 0 until n) {
            val lp = (phase + i / n.toFloat()) % 1f
            val y = lp * h
            val alpha = (1f - abs(lp - 0.5f) * 2f).coerceIn(0f, 1f) * 0.42f
            val x = startX + span * (i / (n - 1f))
            val seg = 9f * density
            val sway = 5f * density
            val p = Path().apply {
                moveTo(x, y)
                quadraticBezierTo(x + sway, y + seg, x, y + seg * 2)
                quadraticBezierTo(x - sway, y + seg * 3, x, y + seg * 4)
            }
            drawPath(p, Cold.copy(alpha = alpha), style = stroke)
        }
    }
}

/** Brilho azulado bem leve varrendo o card da TV quando ligada. */
@Composable
fun TvCardSheen(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "tvcard")
    val p by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(durationMillis = 3400, easing = LinearEasing)), label = "varre",
    )
    Canvas(modifier.fillMaxSize()) {
        val bandW = size.width * 0.18f
        val cx = p * (size.width + bandW * 2) - bandW
        drawRect(
            Color(0xFF4A82DC).copy(alpha = 0.13f),
            topLeft = Offset(cx, 0f),
            size = Size(bandW, size.height),
        )
    }
}

// ----------------------------------------------------------------- telas de detalhe (segunda leva)

/** Despertador antigo de dois sininhos, tocando: balança e solta ondas de som dos lados. */
@Composable
fun RingingAlarmClock(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "alarm")
    val wobble by transition.animateFloat(
        -1f, 1f,
        infiniteRepeatable(tween(durationMillis = 150, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "wobble",
    )
    val wave by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(durationMillis = 480, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "wave",
    )
    val ink = Color(0xFF121417)
    val red = Color(0xFFE0352C)
    Canvas(modifier.fillMaxWidth().height(140.dp)) {
        // Coordenadas no "viewBox" 120x120 do desenho, centradas na largura
        val u = size.height / 120f
        val ox = size.width / 2f - 60f * u
        fun x(v: Float) = ox + v * u
        fun y(v: Float) = v * u
        val sw = 2f * u
        val stroke = Stroke(width = sw, cap = StrokeCap.Round)

        // Ondas de som (fora do balanço, só pulsando)
        val waveAlpha = 0.12f + 0.78f * wave
        val lw = Path().apply {
            moveTo(x(16f), y(52f)); quadraticBezierTo(x(10f), y(66f), x(16f), y(80f))
        }
        val rw = Path().apply {
            moveTo(x(104f), y(52f)); quadraticBezierTo(x(110f), y(66f), x(104f), y(80f))
        }
        drawPath(lw, ink.copy(alpha = waveAlpha), style = stroke)
        drawPath(rw, ink.copy(alpha = waveAlpha), style = stroke)

        // Corpo do despertador, balançando ao redor da base
        rotate(wobble * 5f, pivot = Offset(x(60f), y(90f))) {
            // mostrador
            drawCircle(ink, 34f * u, Offset(x(60f), y(66f)), style = stroke)
            drawCircle(ink.copy(alpha = 0.3f), 26f * u, Offset(x(60f), y(66f)), style = stroke)
            // dois sininhos em cima (domos)
            drawArc(ink, 180f, 180f, false, Offset(x(30f), y(23f)), Size(22f * u, 22f * u), style = stroke)
            drawArc(ink, 180f, 180f, false, Offset(x(68f), y(23f)), Size(22f * u, 22f * u), style = stroke)
            // botão no topo
            drawLine(ink, Offset(x(60f), y(20f)), Offset(x(60f), y(14f)), sw, StrokeCap.Round)
            drawCircle(red, 3f * u, Offset(x(60f), y(12f)))
            // pezinhos
            drawLine(ink, Offset(x(40f), y(96f)), Offset(x(32f), y(106f)), sw, StrokeCap.Round)
            drawLine(ink, Offset(x(80f), y(96f)), Offset(x(88f), y(106f)), sw, StrokeCap.Round)
            // ponteiros
            drawLine(red, Offset(x(60f), y(66f)), Offset(x(60f), y(48f)), sw, StrokeCap.Round)
            drawLine(red, Offset(x(60f), y(66f)), Offset(x(73f), y(74f)), sw, StrokeCap.Round)
        }
    }
}

/** Anel do timer: o arco vai esvaziando conforme o tempo passa (frac = quanto falta, de 1 a 0). */
@Composable
fun TimerRing(frac: Float, paused: Boolean, color: Color, track: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val sw = 6f * density
        val arcSize = Size(size.width - sw, size.height - sw)
        val tl = Offset(sw / 2f, sw / 2f)
        drawArc(track, -90f, 360f, false, tl, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        drawArc(
            if (paused) color.copy(alpha = 0.4f) else color,
            -90f, 360f * frac.coerceIn(0f, 1f), false, tl, arcSize, style = Stroke(sw, cap = StrokeCap.Round),
        )
    }
}

/**
 * Ângulo do sininho do despertador. Enquanto houver despertador marcado, balança de leve;
 * é só pôr o resultado num Modifier.rotate(...) ao redor do ícone.
 */
@Composable
fun bellWobble(ringing: Boolean): Float {
    val transition = rememberInfiniteTransition(label = "bell")
    val w by transition.animateFloat(
        -1f, 1f,
        infiniteRepeatable(tween(durationMillis = 160, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "wobble",
    )
    return if (ringing) w * 13f else 0f
}

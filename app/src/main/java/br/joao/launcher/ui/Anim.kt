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

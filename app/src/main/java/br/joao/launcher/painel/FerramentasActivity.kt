package br.joao.launcher.painel

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** Ferramentas: Nível, Bússola e Régua (só sensores do próprio sistema). */
class FerramentasActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Tela() }
    }

    @Composable
    private fun Tela() {
        var aba by remember { mutableIntStateOf(0) }
        Column(Modifier.fillMaxSize().background(Bg).padding(16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Nível", "Bússola", "Régua").forEachIndexed { i, nome ->
                    val sel = i == aba
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) Accent else Chip).clickable { aba = i }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(nome, color = if (sel) OnAccent else Sub, fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (aba) {
                    0 -> Nivel()
                    1 -> Bussola()
                    else -> Regua()
                }
            }
        }
    }

    // ---------------- Nível ----------------

    @Composable
    private fun Nivel() {
        val ctx = LocalContext.current
        var gx by remember { mutableFloatStateOf(0f) }
        var gy by remember { mutableFloatStateOf(0f) }
        var gz by remember { mutableFloatStateOf(9.8f) }
        DisposableEffect(Unit) {
            val sm = ctx.getSystemService(SensorManager::class.java)
            val s = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    // suaviza um pouco
                    gx += (e.values[0] - gx) * 0.2f
                    gy += (e.values[1] - gy) * 0.2f
                    gz += (e.values[2] - gz) * 0.2f
                }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            if (s != null) sm?.registerListener(l, s, SensorManager.SENSOR_DELAY_UI)
            onDispose { sm?.unregisterListener(l) }
        }

        val g = hypot(hypot(gx, gy), gz).coerceAtLeast(0.01f)
        val inclinacao = Math.toDegrees(kotlin.math.acos((abs(gz) / g).coerceIn(-1f, 1f).toDouble())).roundToInt()
        val nivelado = abs(gx) < 0.2f && abs(gy) < 0.2f && gz > 0
        val cor = if (nivelado) Verde else Accent

        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$inclinacao°", color = cor, fontSize = 52.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            Text(if (nivelado) "Nivelado" else "Incline até zerar", color = Sub, fontSize = 14.sp)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).padding(24.dp)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val raio = min(size.width, size.height) / 2f
                    drawCircle(Linha, raio, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                    drawCircle(Linha, raio * 0.18f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                    drawLine(Linha, Offset(c.x - raio, c.y), Offset(c.x + raio, c.y), 1.5f)
                    drawLine(Linha, Offset(c.x, c.y - raio), Offset(c.x, c.y + raio), 1.5f)
                    // bolha: deslocada pela gravidade (clampada no círculo)
                    val k = raio / 9.8f
                    var bx = gx * k
                    var by = -gy * k
                    val d = hypot(bx, by)
                    val max = raio - raio * 0.18f
                    if (d > max) { bx *= max / d; by *= max / d }
                    drawCircle(cor, raio * 0.17f, Offset(c.x + bx, c.y + by))
                }
            }
        }
    }

    // ---------------- Bússola ----------------

    @Composable
    private fun Bussola() {
        val ctx = LocalContext.current
        var azimute by remember { mutableFloatStateOf(0f) }
        var temSensor by remember { mutableIntStateOf(-1) }
        DisposableEffect(Unit) {
            val sm = ctx.getSystemService(SensorManager::class.java)
            val s = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            temSensor = if (s != null) 1 else 0
            val r = FloatArray(9); val o = FloatArray(3)
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(r, e.values)
                    SensorManager.getOrientation(r, o)
                    var deg = Math.toDegrees(o[0].toDouble()).toFloat()
                    if (deg < 0) deg += 360f
                    // suaviza considerando a volta em 360
                    val diff = ((deg - azimute + 540f) % 360f) - 180f
                    azimute = (azimute + diff * 0.2f + 360f) % 360f
                }
                override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            }
            if (s != null) sm?.registerListener(l, s, SensorManager.SENSOR_DELAY_UI)
            onDispose { sm?.unregisterListener(l) }
        }

        if (temSensor == 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Sem sensor de bússola neste aparelho", color = Sub, fontSize = 15.sp)
            }
            return
        }

        val graus = ((azimute.roundToInt() % 360) + 360) % 360
        val cardeal = cardeal(graus)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$graus°  $cardeal", color = Ink, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).padding(20.dp)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val raio = min(size.width, size.height) / 2f
                    // ponteiro fixo no topo
                    val cam = androidx.compose.ui.graphics.Path().apply {
                        moveTo(c.x, c.y - raio - 2f); lineTo(c.x - 14f, c.y - raio + 20f); lineTo(c.x + 14f, c.y - raio + 20f); close()
                    }
                    drawPath(cam, Accent)
                    rotate(-azimute, c) {
                        drawCircle(Linha, raio, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                        for (a in 0 until 360 step 15) {
                            val maior = a % 90 == 0
                            val r1 = raio - (if (maior) 22f else 12f)
                            val rad = Math.toRadians(a.toDouble())
                            val dx = kotlin.math.sin(rad).toFloat(); val dy = -kotlin.math.cos(rad).toFloat()
                            drawLine(if (maior) Ink else Linha, Offset(c.x + dx * r1, c.y + dy * r1),
                                Offset(c.x + dx * raio, c.y + dy * raio), if (maior) 3f else 1.5f)
                        }
                        val p = android.graphics.Paint().apply {
                            color = 0xFFF0F1F3.toInt(); textSize = raio * 0.16f; isAntiAlias = true
                            textAlign = android.graphics.Paint.Align.CENTER
                            isFakeBoldText = true
                        }
                        val pn = android.graphics.Paint(p).apply { color = 0xFFE0352C.toInt() }
                        val letras = listOf(0 to "N", 90 to "L", 180 to "S", 270 to "O")
                        letras.forEach { (a, txt) ->
                            val rad = Math.toRadians(a.toDouble())
                            val rr = raio - raio * 0.30f
                            val x = c.x + kotlin.math.sin(rad).toFloat() * rr
                            val y = c.y - kotlin.math.cos(rad).toFloat() * rr + p.textSize / 3f
                            drawContext.canvas.nativeCanvas.drawText(txt, x, y, if (txt == "N") pn else p)
                        }
                    }
                }
            }
        }
    }

    private fun cardeal(g: Int): String = when (((g + 22) % 360) / 45) {
        0 -> "N"; 1 -> "NE"; 2 -> "L"; 3 -> "SE"; 4 -> "S"; 5 -> "SO"; 6 -> "O"; else -> "NO"
    }

    // ---------------- Régua ----------------

    @Composable
    private fun Regua() {
        val ctx = LocalContext.current
        val dm = ctx.resources.displayMetrics
        val pxPorMm = dm.ydpi / 25.4f
        Column(Modifier.fillMaxSize()) {
            Text("Encoste o objeto na borda esquerda (cm) ou direita (pol)", color = Sub, fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp))
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.dp)).background(Card)) {
                Canvas(Modifier.fillMaxSize()) {
                    val h = size.height
                    val paint = android.graphics.Paint().apply {
                        color = 0xFFA6ABB5.toInt(); textSize = 26f; isAntiAlias = true
                    }
                    // cm à esquerda
                    var mm = 0
                    var y = 8f
                    while (y < h) {
                        val cm = mm % 10 == 0
                        val meio = mm % 5 == 0
                        val comp = if (cm) 64f else if (meio) 40f else 22f
                        drawLine(Linha, Offset(0f, y), Offset(comp, y), if (cm) 3f else 1.5f)
                        if (cm) drawContext.canvas.nativeCanvas.drawText("${mm / 10}", comp + 10f, y + 9f, paint)
                        mm++
                        y += pxPorMm
                    }
                    // polegadas à direita (1/8")
                    val pxPorPol = dm.ydpi
                    val pxPor8 = pxPorPol / 8f
                    var i = 0
                    var yp = 8f
                    val px = android.graphics.Paint(paint).apply { textAlign = android.graphics.Paint.Align.RIGHT }
                    while (yp < h) {
                        val pol = i % 8 == 0
                        val meia = i % 4 == 0
                        val comp = if (pol) 64f else if (meia) 40f else 22f
                        drawLine(Linha, Offset(size.width - comp, yp), Offset(size.width, yp), if (pol) 3f else 1.5f)
                        if (pol) drawContext.canvas.nativeCanvas.drawText("${i / 8}", size.width - comp - 10f, yp + 9f, px)
                        i++
                        yp += pxPor8
                    }
                }
            }
            Text("Precisão depende do seu aparelho; confira com algo de medida conhecida.",
                color = Sub, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }

    companion object {
        private val Bg = Color(0xFF1E2025)
        private val Card = Color(0xFF272A30)
        private val Ink = Color(0xFFF0F1F3)
        private val Sub = Color(0xFFA6ABB5)
        private val Chip = Color(0xFF343945)
        private val Linha = Color(0xFF454B57)
        private val Accent = Color(0xFFFFCF4A)
        private val OnAccent = Color(0xFF1E2025)
        private val Verde = Color(0xFF5BBE8A)
    }
}

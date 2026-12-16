package br.joao.launcher.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.BatteryManager
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.graphics.PathParser
import br.joao.launcher.LauncherApp
import br.joao.launcher.R
import br.joao.launcher.data.BatteryItem
import br.joao.launcher.data.DeviceKind
import br.joao.launcher.data.WeatherState
import br.joao.launcher.ui.Glyphs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget para a tela de bloqueio (via Good Lock › LockStar) e também para a tela inicial:
 * baterias (celular sempre; relógio e fones só quando conectados) + pílula do clima.
 * É desenhado como uma imagem para ficar igual ao visual do launcher.
 */
class LockWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val app = context.applicationContext as LauncherApp
                if (app.weather.isStale()) app.weather.refresh()
                ids.forEach { render(context, manager, it) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        render(context, manager, id)
    }

    companion object {
        private const val RED = 0xFFE0352C.toInt()
        private const val INK = 0xFFF4F6F8.toInt()
        private const val INK_MUTED = 0x9EF4F6F8.toInt()

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LockWidget::class.java))
            ids.forEach { runCatching { render(context, manager, it) } }
        }

        /** Itens de bateria atuais (celular com leitura direta se o monitor ainda não rodou). */
        fun currentItems(context: Context): List<BatteryItem> {
            val app = context.applicationContext as LauncherApp
            return app.batteries.items.value.map {
                if (it.kind == DeviceKind.PHONE && it.level < 0) phoneBattery(context) else it
            }
        }

        // Cores por nível de carga (desenho verde ≥50, amarelo 20–49, vermelho <20).
        private const val BAT_GREEN = 0xFF35C178.toInt()
        private const val BAT_AMBER = 0xFFFFC94D.toInt()
        private const val BAT_RED = 0xFFE0352C.toInt()

        private fun levelColor(level: Int): Int = when {
            level < 0 -> INK_MUTED      // aparelho sem leitura de bateria
            level < 20 -> BAT_RED
            level < 50 -> BAT_AMBER
            else -> BAT_GREEN
        }

        /**
         * Widget de baterias da tela inicial (4×1): um anel por aparelho, com o ícone do
         * aparelho no centro e a cor conforme a carga. Fundo (pílula) bem translúcido.
         * Desenhado no tamanho natural; o ImageView (fitCenter) ajusta para a área do widget.
         */
        fun batteryBitmap(
            context: Context,
            items: List<BatteryItem>,
            pill: Int = 0xE60D0F12.toInt(),
            track: Int = 0x2BFFFFFF,
            compact: Boolean = false,
        ): Bitmap {
            val d = context.resources.displayMetrics.density
            val unit = 24 * d
            val gauge = unit * 2.0f           // diâmetro do medidor (pequeno, estilo Samsung)
            val stroke = unit * 0.28f         // espessura do arco
            // compacto: anéis mais juntos e menos margem → ficam maiores em espaço estreito
            val slot = gauge * (if (compact) 1.3f else 2.1f)
            val iconSize = gauge * 0.46f      // ícone do aparelho no centro
            val marginX = gauge * (if (compact) 0.3f else 0.9f)
            val marginY = gauge * (if (compact) 0.3f else 0.42f)

            // Lugares fixos como na Samsung: celular, relógio e fones (cinza quando desconectados).
            val byKind = items.associateBy { it.kind }
            val slots = listOf(DeviceKind.PHONE, DeviceKind.WATCH, DeviceKind.BUDS)
                .map { byKind[it] ?: BatteryItem(it, -1) }
            val n = slots.size

            val w = (slot * n + marginX * 2).toInt().coerceAtLeast(1)
            val h = (gauge + marginY * 2).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)

            // Pílula de fundo escura (lê em qualquer papel de parede).
            c.drawRoundRect(
                RectF(0f, 0f, w.toFloat(), h.toFloat()), h * 0.46f, h * 0.46f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pill },
            )

            val cy = h / 2f
            slots.forEachIndexed { i, b ->
                val cx = marginX + slot * i + slot / 2f
                val col = levelColor(b.level)
                val inset = stroke / 2f + 1f * d
                val rect = RectF(cx - gauge / 2f + inset, cy - gauge / 2f + inset, cx + gauge / 2f - inset, cy + gauge / 2f - inset)

                // Medidor em arco aberto embaixo (270°), como o da Samsung.
                c.drawArc(rect, 135f, 270f, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = stroke; color = track; strokeCap = Paint.Cap.ROUND
                })
                if (b.level in 0..100) {
                    c.drawArc(rect, 135f, 270f * (b.level / 100f), false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; strokeWidth = stroke; color = col; strokeCap = Paint.Cap.ROUND
                    })
                }

                // Ícone do aparelho no centro, na cor do nível.
                drawGlyphTinted(c, b.kind.glyph, cx - iconSize / 2f, cy - iconSize / 2f, iconSize, col)
            }
            return bmp
        }

        /** Desenha um glyph com uma única cor (ignora o vermelho/tinta padrão das partes). */
        private fun drawGlyphTinted(c: Canvas, name: String, x: Float, y: Float, size: Float, color: Int) {
            val parts = Glyphs.all[name] ?: return
            val s = size / 24f
            c.save()
            c.translate(x, y)
            c.scale(s, s)
            for (part in parts) {
                val path = runCatching { PathParser.createPathFromPathData(part.d) }.getOrNull() ?: continue
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    if (part.fill) {
                        style = Paint.Style.FILL
                    } else {
                        style = Paint.Style.STROKE
                        strokeWidth = part.width
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                }
                c.drawPath(path, paint)
            }
            c.restore()
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val app = context.applicationContext as LauncherApp
            val items = app.batteries.items.value.map { item ->
                if (item.kind == DeviceKind.PHONE && item.level < 0) phoneBattery(context) else item
            }
            val bmp = draw(context, items, app.weather.cached())
            val views = RemoteViews(context.packageName, R.layout.widget_lock)
            views.setImageViewBitmap(R.id.widget_image, bmp)
            manager.updateAppWidget(id, views)
        }

        private fun phoneBattery(context: Context): BatteryItem {
            val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            return BatteryItem(DeviceKind.PHONE, if (level >= 0 && scale > 0) level * 100 / scale else -1)
        }

        private fun typeface(context: Context, res: Int, weight: Int): Typeface = runCatching {
            val font = Font.Builder(context.resources, res).setFontVariationSettings("'wght' $weight").build()
            Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).build()
        }.getOrDefault(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD))

        /**
         * Desenha no tamanho natural do conteúdo; o ImageView (fitCenter) amplia ou reduz
         * para ocupar a área inteira do widget sem cortar nada, com qualquer número de aparelhos.
         */
        private fun draw(context: Context, items: List<BatteryItem>, weather: WeatherState?, panel: Boolean = false): Bitmap {
            val d = context.resources.displayMetrics.density
            val unit = 24 * d
            val display = typeface(context, R.font.archivo, 800)
            val body = typeface(context, R.font.manrope, 600)

            // Medidas da linha das baterias.
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; typeface = display; textSize = unit * 0.95f }
            val icon = unit * 1.05f
            val gap = unit * 0.35f
            val spacing = unit * 1.1f
            val widths = items.map { b -> icon + gap + textPaint.measureText(label(b)) }
            val row1W = widths.sum() + spacing * (items.size - 1).coerceAtLeast(0)

            // Medidas da pílula do clima.
            val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; typeface = display; textSize = unit * 1.1f }
            val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; typeface = body; textSize = unit * 0.72f }
            val wIcon = unit * 1.25f
            val pin = unit * 0.7f
            val padX = unit * 0.7f
            val sepW = 1.5f * d
            val temp = weather?.let { "${it.temp}°" } ?: ""
            val inner = if (weather == null) 0f else wIcon + gap + tempPaint.measureText(temp) + gap * 2 + sepW + gap * 2 +
                pin + gap * 0.5f + cityPaint.measureText(weather.city)
            val pillW = if (weather == null) 0f else inner + padX * 2

            val margin = unit * (if (panel) 0.9f else 0.4f)
            val rowH = unit * 2.3f
            val rows = if (weather != null) 2 else 1
            val w = (maxOf(row1W, pillW) + margin * 2).toInt().coerceAtLeast(1)
            val h = (rowH * rows).toInt()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)

            // Fundo (pílula) atrás, só no widget da tela inicial — para ler em qualquer papel de parede.
            if (panel) {
                val r = RectF(0f, 0f, w.toFloat(), h.toFloat())
                c.drawRoundRect(r, h * 0.34f, h * 0.34f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC121419.toInt() })
            }

            // Linha 1: baterias, centralizadas.
            var x = (w - row1W) / 2f
            val cy1 = rowH / 2f
            items.forEachIndexed { i, b ->
                drawGlyph(c, b.kind.glyph, x, cy1 - icon / 2, icon)
                textPaint.color = if (b.level in 0..20) RED else INK
                c.drawText(label(b), x + icon + gap, cy1 + textPaint.textSize * 0.36f, textPaint)
                x += widths[i] + spacing
            }

            // Linha 2: pílula do clima.
            if (weather != null) {
                val cy2 = rowH * 1.5f
                val pillH = unit * 2.0f
                val left = (w - pillW) / 2f
                val rect = RectF(left, cy2 - pillH / 2, left + pillW, cy2 + pillH / 2)
                c.drawRoundRect(rect, pillH / 2, pillH / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x80000000.toInt() })
                c.drawRoundRect(
                    rect, pillH / 2, pillH / 2,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x14FFFFFF; strokeWidth = 1 * d },
                )

                var px = rect.left + padX
                drawGlyph(c, weather.glyph, px, cy2 - wIcon / 2, wIcon)
                px += wIcon + gap
                c.drawText(temp, px, cy2 + tempPaint.textSize * 0.36f, tempPaint)
                px += tempPaint.measureText(temp) + gap * 2
                c.drawRect(px, cy2 - unit * 0.45f, px + sepW, cy2 + unit * 0.45f, Paint().apply { color = 0x40FFFFFF })
                px += sepW + gap * 2
                drawGlyph(c, "pin", px, cy2 - pin / 2, pin)
                px += pin + gap * 0.5f
                c.drawText(weather.city, px, cy2 + cityPaint.textSize * 0.36f, cityPaint)
            }
            return bmp
        }

        private fun label(b: BatteryItem) = if (b.level >= 0) "${b.level}%" else "—"

        private fun drawGlyph(c: Canvas, name: String, x: Float, y: Float, size: Float) {
            val parts = Glyphs.all[name] ?: return
            val s = size / 24f
            c.save()
            c.translate(x, y)
            c.scale(s, s)
            for (part in parts) {
                val path = runCatching { PathParser.createPathFromPathData(part.d) }.getOrNull() ?: continue
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (part.red) RED else INK
                    if (part.fill) {
                        style = Paint.Style.FILL
                    } else {
                        style = Paint.Style.STROKE
                        strokeWidth = part.width
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                }
                c.drawPath(path, paint)
            }
            c.restore()
        }

        @Suppress("unused")
        private val muted = INK_MUTED + Color.TRANSPARENT
    }
}

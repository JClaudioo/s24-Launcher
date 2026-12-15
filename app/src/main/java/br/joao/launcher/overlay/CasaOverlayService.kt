package br.joao.launcher.overlay

import android.app.Service
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import br.joao.launcher.MainActivity
import br.joao.launcher.data.CasaClient
import br.joao.launcher.data.CasaState
import br.joao.launcher.data.TvHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Overlay flutuante do Casa (ar + TV), por cima de qualquer app, sem fechar o que está na tela.
 * Botão ⏻ liga/desliga o ar e a TV (verde quando ligado). Ar: − temp + Dormir. TV: vol− vol+ HDMI.
 * Cores Café (dia) / Teatro (noite), seguindo o modo do celular. Abrir de novo com ele aberto: fecha.
 */
class CasaOverlayService : Service() {
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val lp = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL }

    private var root: View? = null
    private var tempView: TextView? = null
    private var statusView: TextView? = null
    private var hdmiView: TextView? = null
    private var sleepView: TextView? = null
    private var acPower: PowerButton? = null
    private var tvPower: PowerButton? = null
    private var acChips: List<TextView> = emptyList()
    private var tvChips: List<TextView> = emptyList()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var hdmi = 2

    private lateinit var casa: CasaClient
    private lateinit var tv: TvHub

    // Paleta Café/Teatro conforme o modo claro/escuro
    private val night get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val cBg get() = if (night) 0xF2272A30.toInt() else 0xFAF3EFE6.toInt()
    private val cLine get() = if (night) 0xFF3A3F49.toInt() else 0xFFDED7C8.toInt()
    private val cInk get() = if (night) 0xFFF0F1F3.toInt() else 0xFF22201C.toInt()
    private val cMuted get() = if (night) 0xFF9AA0AA.toInt() else 0xFF5A5F66.toInt()
    private val cChip get() = if (night) 0xFF343945.toInt() else 0xFFE7E1D4.toInt()
    private val cAccent get() = if (night) 0xFFFFCF4A.toInt() else 0xFFC8372D.toInt()
    private val cGreen get() = if (night) 0xFF5BBE8A.toInt() else 0xFF2E7D5B.toInt()
    private val onGreen get() = if (night) 0xFF15171B.toInt() else Color.WHITE

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        casa = CasaClient(this)
        tv = TvHub(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (root != null) { stopSelf(); return START_NOT_STICKY } // já aberto: alterna (fecha)
        casa.start(); tv.ensure()
        scope.launch { runCatching { casa.refresh(ac = true) } }
        show()
        scope.launch {
            casa.state.collect { st ->
                val on = st?.acOn == true
                tempView?.text = acText(st)
                statusView?.text = acStatus(st)
                acPower?.setOn(on)
                setRowEnabled(acChips, on)
                sleepView?.let { paintChip(it, st?.acSleep == true) }
            }
        }
        scope.launch {
            tv.state.collect { st ->
                tvPower?.setOn(st.lgOn)
                setRowEnabled(tvChips, st.lgOn)
                hdmiView?.text = if (st.lgInputName.isNotBlank()) st.lgInputName else "HDMI"
            }
        }
        return START_NOT_STICKY
    }

    private fun show() {
        val pad = dp(18)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, dp(16))
            background = GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setColor(cBg); setStroke(dp(1), cLine) }
        }

        // Cabeçalho: "Casa" (grande) + status (modo/quarto) + fechar
        val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = mw() }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        titleCol.addView(text("Casa", cInk, 21f, bold = true))
        statusView = text("Controle rápido", cMuted, 13f)
        titleCol.addView(statusView)
        titleRow.addView(titleCol)
        titleRow.addView(text("×", cMuted, 22f, bold = true).apply { setPadding(dp(14), dp(2), dp(6), dp(2)); setOnClickListener { stopSelf() } })
        enableDrag(titleRow)
        container.addView(titleRow)
        container.addView(space(dp(16)))

        // AR: ⏻ − 23° + Dormir (preenchendo a largura)
        acPower = powerBtn { casa.send("/ac?power=toggle") }
        tempView = TextView(this).apply {
            text = "23°"; setTextColor(cAccent); textSize = 19f; isSingleLine = true; gravity = Gravity.CENTER
            setPadding(0, dp(13), 0, dp(13)); background = chipBg()
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(7) }
        }
        sleepView = chipW("Dormir") { casa.send("/ac?sleep=toggle") }
        val acMinus = chipW("−") { casa.send("/ac?delta=-1") }
        val acPlus = chipW("+") { casa.send("/ac?delta=1") }
        acChips = listOf(acMinus, tempView!!, acPlus, sleepView!!)
        container.addView(fillRow(acPower!!, "Ar", acMinus, tempView!!, acPlus, sleepView!!))
        container.addView(space(dp(10)))

        // TV: ⏻ vol− vol+ [entrada] (preenchendo a largura)
        tvPower = powerBtn { tv.lgPower() }
        hdmiView = chipW("HDMI") { hdmi = hdmi % 3 + 1; tv.lg.input(hdmi) }
        val volDown = chipW("vol −") { tv.lg.volumeDown() }
        val volUp = chipW("vol +") { tv.lg.volumeUp() }
        tvChips = listOf(volDown, volUp, hdmiView!!)
        container.addView(fillRow(tvPower!!, "TV", volDown, volUp, hdmiView!!))
        container.addView(space(dp(16)))

        // Começam travados: só liberam depois de ligar o ar/TV no botão ⏻.
        setRowEnabled(acChips, false)
        setRowEnabled(tvChips, false)

        // Abrir Casa (tela cheia: alarmes, cenas, TV box…)
        container.addView(chipWide("Abrir Casa  ›") { openCasaFull() })

        root = container
        val screenW = resources.displayMetrics.widthPixels
        lp.width = minOf(screenW - dp(24), dp(480))
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT
        lp.y = dp(90) // acima da barra de gestos
        runCatching { wm.addView(container, lp) }
    }

    private fun acText(st: CasaState?): String = when {
        st == null || !st.acConfigured -> "Ar"
        st.acOn -> "${st.acTarget}°"
        else -> "Off"
    }

    private fun acStatus(st: CasaState?): String {
        if (st == null || !st.acConfigured) return "Controle rápido"
        val room = st.acRoom?.let { " · Quarto $it°" } ?: ""
        val base = if (st.acOn) st.acModeLabel.ifBlank { "Ligado" } else "Desligado"
        val sleep = if (st.acOn && st.acSleep) " · Dormir" else ""
        return base + sleep + room
    }

    private fun openCasaFull() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(MainActivity.OPEN_CASA)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        stopSelf()
    }

    // --- construtores de view ---
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * resources.displayMetrics.density
    private fun mw() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun text(s: String, color: Int, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = s; setTextColor(color); textSize = size; isSingleLine = true
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun space(w: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(w, w) }

    private fun chipBg() = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(cChip) }

    /** Chip que preenche a largura (peso), para as linhas do ar e da TV. */
    private fun chipW(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; setTextColor(cInk); textSize = 15f; isSingleLine = true; gravity = Gravity.CENTER
        setPadding(dp(4), dp(13), dp(4), dp(13)); background = chipBg()
        isClickable = true; setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(7) }
    }

    /** Chip largo (botão "Abrir Casa"). */
    private fun chipWide(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; setTextColor(cInk); textSize = 16f; isSingleLine = true; gravity = Gravity.CENTER
        setPadding(dp(14), dp(15), dp(14), dp(15)); background = chipBg()
        isClickable = true; setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    /** Pinta um chip como "ativo" (fundo verde) ou normal — usado no Dormir. */
    private fun paintChip(v: TextView, active: Boolean) {
        if (active) {
            v.background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(cGreen) }
            v.setTextColor(onGreen)
        } else {
            v.background = chipBg()
            v.setTextColor(cInk)
        }
    }

    /** Libera (ou trava) os botões de uma linha — ficam acessíveis só com o aparelho ligado. */
    private fun setRowEnabled(chips: List<TextView>, enabled: Boolean) {
        chips.forEach { it.isClickable = enabled; it.alpha = if (enabled) 1f else 0.38f }
    }

    private fun powerBtn(onClick: () -> Unit) = PowerButton().apply {
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        isClickable = true; setOnClickListener { onClick() }
    }

    /** Linha com ⏻ + rótulo fixos à esquerda e os chips preenchendo o resto da largura. */
    private fun fillRow(power: View, label: String, vararg chips: View): LinearLayout {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = mw() }
        r.addView(power)
        r.addView(text(label, cMuted, 15f).apply { setPadding(dp(11), 0, dp(2), 0) })
        chips.forEach { r.addView(it) }
        return r
    }

    private fun enableDrag(handle: View) {
        handle.setOnTouchListener(object : View.OnTouchListener {
            var startY = 0f; var baseY = 0
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { startY = e.rawY; baseY = lp.y; return true }
                    MotionEvent.ACTION_MOVE -> {
                        lp.y = (baseY + (startY - e.rawY)).toInt().coerceAtLeast(0) // gravidade BOTTOM: subir = +y
                        runCatching { wm.updateViewLayout(root, lp) }
                        return true
                    }
                }
                return false
            }
        })
    }

    override fun onDestroy() {
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        runCatching { casa.stop() }
        runCatching { tv.stop() }
        scope.cancel()
        super.onDestroy()
    }

    /** Botão redondo de liga/desliga (símbolo ⏻ desenhado à mão, sem depender de fonte). */
    private inner class PowerButton : View(this@CasaOverlayService) {
        private var on = false
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        init { setWillNotDraw(false) }

        fun setOn(v: Boolean) { if (on != v) { on = v; invalidate() } }

        override fun onDraw(c: Canvas) {
            val cx = width / 2f; val cy = height / 2f
            val r = minOf(width, height) / 2f - dpf(1f)

            // Fundo: verde quando ligado, vazado (contorno) quando desligado.
            if (on) {
                p.style = Paint.Style.FILL; p.color = cGreen
                c.drawCircle(cx, cy, r, p)
            } else {
                p.style = Paint.Style.STROKE; p.strokeWidth = dpf(2f); p.color = cLine
                c.drawCircle(cx, cy, r - dpf(1f), p)
            }

            // Símbolo de energia (arco com fenda no topo + risco vertical).
            p.style = Paint.Style.STROKE
            p.strokeWidth = dpf(2.3f)
            p.strokeCap = Paint.Cap.ROUND
            p.color = if (on) onGreen else cMuted
            val gr = r * 0.44f
            val rect = RectF(cx - gr, cy - gr, cx + gr, cy + gr)
            c.drawArc(rect, -62f, 304f, false, p) // fenda centrada no topo
            c.drawLine(cx, cy - gr * 1.25f, cx, cy - gr * 0.1f, p)
        }
    }
}

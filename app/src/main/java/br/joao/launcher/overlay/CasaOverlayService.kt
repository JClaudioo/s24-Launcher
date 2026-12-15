package br.joao.launcher.overlay

import android.app.Service
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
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
 * Os botões agem na hora. Cores Café (dia) / Teatro (noite), seguindo o modo do celular.
 * Abrir de novo com ele aberto: fecha (alterna).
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
    private var acDot: View? = null
    private var tvDot: View? = null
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
                tempView?.text = acText(st)
                statusView?.text = acStatus(st)
                acDot?.let { paintDot(it, st?.acOn == true) }
            }
        }
        scope.launch {
            tv.state.collect { st ->
                tvDot?.let { paintDot(it, st.lgOn) }
                hdmiView?.text = if (st.lgInputName.isNotBlank()) st.lgInputName else "HDMI"
            }
        }
        return START_NOT_STICKY
    }

    private fun show() {
        val pad = dp(16)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(12), pad, pad)
            background = GradientDrawable().apply { cornerRadius = dp(26).toFloat(); setColor(cBg); setStroke(dp(1), cLine) }
        }

        // Cabeçalho: "Casa" + status (modo/quarto) + fechar
        val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = mw() }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        titleCol.addView(text("Casa", cInk, 15f, bold = true))
        statusView = text("Controle rápido", cMuted, 12f)
        titleCol.addView(statusView)
        titleRow.addView(titleCol)
        titleRow.addView(text("×", cMuted, 22f, bold = true).apply { setPadding(dp(14), dp(2), dp(6), dp(2)); setOnClickListener { stopSelf() } })
        enableDrag(titleRow)
        container.addView(titleRow)
        container.addView(space(dp(12)))

        // AR: ⬤ − 18° + modo (preenchendo a largura)
        acDot = dot { casa.send("/ac?power=toggle") }
        tempView = TextView(this).apply {
            text = "18°"; setTextColor(cInk); textSize = 17f; isSingleLine = true; gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(10)); background = chipBg()
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) }
        }
        container.addView(fillRow(acDot!!, "Ar",
            chipW("−") { casa.send("/ac?delta=-1") },
            tempView!!,
            chipW("+") { casa.send("/ac?delta=1") },
            chipW("modo") { casa.send("/ac?mode=next") },
        ))
        container.addView(space(dp(9)))

        // TV: ⬤ vol− vol+ [entrada] (preenchendo a largura)
        tvDot = dot { tv.lgPower() }
        hdmiView = chipW("HDMI") { hdmi = hdmi % 3 + 1; tv.lg.input(hdmi) }
        container.addView(fillRow(tvDot!!, "TV",
            chipW("vol −") { tv.lg.volumeDown() },
            chipW("vol +") { tv.lg.volumeUp() },
            hdmiView!!,
        ))
        container.addView(space(dp(12)))

        // Abrir Casa (tela cheia: alarmes, cenas, TV box…)
        container.addView(chipWide("Abrir Casa  ›") { openCasaFull() })

        root = container
        val screenW = resources.displayMetrics.widthPixels
        lp.width = minOf(screenW - dp(24), dp(480))
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT
        lp.y = dp(90)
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
        return (if (st.acOn) st.acModeLabel.ifBlank { "Ligado" } else "Desligado") + room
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
    private fun mw() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun text(s: String, color: Int, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = s; setTextColor(color); textSize = size; isSingleLine = true
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun space(w: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(w, w) }

    private fun chipBg() = GradientDrawable().apply { cornerRadius = dp(13).toFloat(); setColor(cChip) }

    /** Chip que preenche a largura (peso), para as linhas do ar e da TV. */
    private fun chipW(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; setTextColor(cInk); textSize = 14f; isSingleLine = true; gravity = Gravity.CENTER
        setPadding(dp(4), dp(10), dp(4), dp(10)); background = chipBg()
        isClickable = true; setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) }
    }

    /** Chip largo (botão "Abrir Casa"). */
    private fun chipWide(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label; setTextColor(cInk); textSize = 15f; isSingleLine = true; gravity = Gravity.CENTER
        setPadding(dp(14), dp(12), dp(14), dp(12)); background = chipBg()
        isClickable = true; setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    private fun dot(onClick: () -> Unit) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
        isClickable = true; setOnClickListener { onClick() }
        paintDot(this, false)
    }

    private fun paintDot(v: View, on: Boolean) {
        v.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (on) setColor(cAccent) else { setColor(Color.TRANSPARENT); setStroke(dp(2), cMuted) }
        }
    }

    /** Linha com ⬤ + rótulo fixos à esquerda e os chips preenchendo o resto da largura. */
    private fun fillRow(dot: View, label: String, vararg chips: View): LinearLayout {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = mw() }
        r.addView(dot)
        r.addView(text(label, cMuted, 13f).apply { setPadding(dp(10), 0, dp(2), 0) })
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
}

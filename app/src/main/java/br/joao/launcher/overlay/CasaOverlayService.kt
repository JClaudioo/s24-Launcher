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
    private var acDot: View? = null
    private var tvDot: View? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var hdmi = 2

    // Paleta Café/Teatro conforme o modo claro/escuro
    private val night get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val cBg get() = if (night) 0xFF272A30.toInt() else 0xFFF3EFE6.toInt()
    private val cLine get() = if (night) 0xFF3A3F49.toInt() else 0xFFDED7C8.toInt()
    private val cInk get() = if (night) 0xFFF0F1F3.toInt() else 0xFF22201C.toInt()
    private val cMuted get() = if (night) 0xFF9AA0AA.toInt() else 0xFF5A5F66.toInt()
    private val cChip get() = if (night) 0xFF2E323A.toInt() else 0xFFE7E1D4.toInt()
    private val cAccent get() = if (night) 0xFFFFCF4A.toInt() else 0xFFC8372D.toInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        casa = CasaClient(this)
        tv = TvHub(this)
    }

    private lateinit var casa: CasaClient
    private lateinit var tv: TvHub

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (root != null) { stopSelf(); return START_NOT_STICKY } // já aberto: alterna (fecha)
        casa.start(); tv.ensure()
        scope.launch { runCatching { casa.refresh(ac = true) } }
        show()
        scope.launch { casa.state.collect { st -> tempView?.text = acText(st); acDot?.let { paintDot(it, st?.acOn == true) } } }
        scope.launch { tv.state.collect { st -> tvDot?.let { paintDot(it, st.lgOn) } } }
        return START_NOT_STICKY
    }

    private fun show() {
        val pad = dp(12)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, dp(8), pad, pad)
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(cBg); setStroke(dp(1), cLine) }
        }

        // Cabeçalho: "Casa" + arrastar + fechar
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(text("Casa", cInk, 13f, bold = true))
        header.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(text("×", cMuted, 20f, bold = true).apply {
            setPadding(dp(10), dp(4), dp(6), dp(4)); setOnClickListener { stopSelf() }
        })
        enableDrag(header)
        container.addView(header)
        container.addView(space(dp(6)))

        // Linha do AR
        acDot = dot { casa.send("/ac?power=toggle") }
        tempView = text("Ar", cInk, 17f, bold = true).apply { setPadding(dp(6), 0, dp(6), 0) }
        val acRow = row(
            acDot!!,
            text("Ar", cMuted, 12f),
            chip("−") { casa.send("/ac?delta=-1") },
            tempView!!,
            chip("+") { casa.send("/ac?delta=1") },
            chip("modo") { casa.send("/ac?mode=next") },
        )
        container.addView(acRow)
        container.addView(space(dp(8)))

        // Linha da TV
        tvDot = dot { tv.lgPower() }
        val tvRow = row(
            tvDot!!,
            text("TV", cMuted, 12f),
            chip("vol −") { tv.lg.volumeDown() },
            chip("vol +") { tv.lg.volumeUp() },
            chip("HDMI") { hdmi = hdmi % 3 + 1; tv.lg.input(hdmi) },
        )
        container.addView(tvRow)
        container.addView(space(dp(10)))

        // Abrir Casa (tela cheia: alarmes, cenas, TV box…)
        container.addView(chip("Abrir Casa  ›", wide = true) {
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .setAction(MainActivity.OPEN_CASA)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            stopSelf()
        })

        root = container
        // Largura fixa (janela de overlay com WRAP encolhe para um fiapo): usa a largura da tela com margem.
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

    // --- construtores de view ---
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(s: String, color: Int, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = s; setTextColor(color); textSize = size
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun space(w: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(w, w) }

    private fun chip(label: String, wide: Boolean = false, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(cInk); textSize = 15f; gravity = Gravity.CENTER
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = GradientDrawable().apply { cornerRadius = dp(13).toFloat(); setColor(cChip) }
        isClickable = true
        setOnClickListener { onClick() }
        layoutParams = if (wide) LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        else LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    private fun dot(onClick: () -> Unit) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
        isClickable = true
        setOnClickListener { onClick() }
        paintDot(this, false)
    }

    private fun paintDot(v: View, on: Boolean) {
        v.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (on) setColor(cAccent) else { setColor(Color.TRANSPARENT); setStroke(dp(2), cMuted) }
        }
    }

    private fun row(vararg views: View): LinearLayout {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        views.forEachIndexed { i, v ->
            if (i > 0) r.addView(space(dp(8)))
            r.addView(v)
        }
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

package br.joao.launcher.painel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.widget.NestedScrollView
import br.joao.launcher.LauncherApp
import br.joao.launcher.MainActivity
import br.joao.launcher.R
import br.joao.launcher.data.BatteryItem
import br.joao.launcher.data.CasaClient
import br.joao.launcher.data.DeviceKind
import br.joao.launcher.data.Launch
import br.joao.launcher.data.TvHub
import br.joao.launcher.media.MediaMonitor
import br.joao.launcher.media.NowPlaying
import br.joao.launcher.overlay.CasaOverlayActivity
import br.joao.launcher.widget.LockWidget
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Painel lateral próprio (substituto do Edge). Usa overlay comum
 * (SYSTEM_ALERT_WINDOW), sem serviço de acessibilidade — então não mexe
 * com os apps de banco. Uma alça discreta na borda abre o painel deslizante.
 */
class PainelService : Service() {

    private lateinit var wm: WindowManager
    private var alca: View? = null
    private var painel: View? = null

    private val handler = Handler(Looper.getMainLooper())
    private val escopo = MainScope()
    private var pilula: View? = null
    private var media: MediaMonitor? = null
    private var mediaIniciado = false
    private var receiversOk = false
    private var casa: CasaClient? = null
    private var tv: TvHub? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)
        Torch.observar(this)
        media = MediaMonitor(this)
        garantirMedia()
        registrarAvisos()
    }

    /** Liga o MediaMonitor assim que o acesso a notificações existir (checa a cada abertura). */
    private fun garantirMedia() {
        val m = media ?: return
        if (mediaIniciado) return
        if (m.hasAccess()) {
            runCatching { m.start() }
            mediaIniciado = true
        }
    }

    // ---------- avisos da pílula (carregando, bluetooth) ----------

    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_POWER_CONNECTED)
                mostrarPilula(R.drawable.ic_raio, "${nivelBateria()}%", "carregando")
        }
    }

    private fun registrarAvisos() {
        if (receiversOk) return
        runCatching {
            registerReceiver(receptor, IntentFilter(Intent.ACTION_POWER_CONNECTED), Context.RECEIVER_NOT_EXPORTED)
        }
        receiversOk = true
        // Bluetooth e música vêm dos fluxos (confiável, sem depender de broadcast)
        escopo.launch { (application as LauncherApp).batteries.items.collect { detectarFone(it) } }
        escopo.launch { media?.state?.collect { detectarMusica(it) } }
    }

    private fun nivelBateria(): Int {
        val bm = getSystemService(BatteryManager::class.java)
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    }

    // Bluetooth: dispara quando um fone/relógio novo aparece no monitor de bateria
    private var fonesAntes: Set<String> = emptySet()
    private var primeiraBateria = true
    private fun detectarFone(lista: List<BatteryItem>) {
        val conectados = lista.filter { it.kind == DeviceKind.BUDS || it.kind == DeviceKind.WATCH }
        val chaves = conectados.map { it.kind.name + it.address }.toSet()
        if (!primeiraBateria) {
            val novos = chaves - fonesAntes
            conectados.firstOrNull { (it.kind.name + it.address) in novos }?.let { item ->
                val sub = item.level.takeIf { it in 0..100 }?.let { "$it%" } ?: "conectado"
                mostrarPilula(R.drawable.ic_bt, item.kind.label, sub)
            }
        }
        fonesAntes = chaves
        primeiraBateria = false
    }

    // Música: só a capa do álbum, ao trocar de faixa
    private var ultimaFaixa: String? = null
    private var primeiraMusica = true
    private fun detectarMusica(np: NowPlaying?) {
        val id = np?.let { it.mediaId.ifBlank { it.title } }
        if (np != null && !id.isNullOrBlank() && id != ultimaFaixa) {
            ultimaFaixa = id
            val bmp = runCatching { np.art?.asAndroidBitmap() }.getOrNull()
            if (!primeiraMusica && bmp != null && np.playing) mostrarCapaPilula(bmp)
        }
        if (np == null) ultimaFaixa = null
        primeiraMusica = false
    }

    /** Pílula escura (estilo ilha) logo abaixo da câmera; some sozinha. */
    private fun mostrarPilula(iconRes: Int, texto: String, sub: String?) {
        val caixa = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16).toInt(), dp(9).toInt(), dp(16).toInt(), dp(9).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(22f)
                setColor(0xF015171A.toInt())
            }
            addView(
                ImageView(this@PainelService).apply {
                    setImageDrawable(resDrawable(iconRes)); setColorFilter(0xFF5BBE8A.toInt())
                },
                LinearLayout.LayoutParams(dp(20).toInt(), dp(20).toInt()),
            )
            addView(
                TextView(this@PainelService).apply {
                    text = texto; setTextColor(0xFFF0F1F3.toInt()); textSize = 14f
                    setPadding(dp(10).toInt(), 0, 0, 0); maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                },
            )
            if (!sub.isNullOrBlank()) addView(
                TextView(this@PainelService).apply {
                    text = sub; setTextColor(0xFFA6ABB5.toInt()); textSize = 13f
                    setPadding(dp(8).toInt(), 0, 0, 0); maxLines = 1
                },
            )
        }
        exibirPilula(caixa)
    }

    /** Pílula só com a capa do álbum (música), sem texto. */
    private fun mostrarCapaPilula(bmp: Bitmap) {
        val caixa = FrameLayout(this).apply {
            setPadding(dp(5).toInt(), dp(5).toInt(), dp(5).toInt(), dp(5).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE; cornerRadius = dp(20f); setColor(0xF015171A.toInt())
            }
            addView(
                ImageView(this@PainelService).apply {
                    setImageBitmap(bmp)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    clipToOutline = true
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE; cornerRadius = dp(15f); setColor(0xFF2A2E34.toInt())
                    }
                },
                FrameLayout.LayoutParams(dp(42).toInt(), dp(42).toInt()),
            )
        }
        exibirPilula(caixa)
    }

    /** Coloca a pílula logo abaixo da câmera, anima e some em ~4s. */
    private fun exibirPilula(view: View) {
        if (!Settings.canDrawOverlays(this)) return
        handler.removeCallbacksAndMessages(null)
        esconderPilula()
        val lp = params().apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = alturaBarra() + dp(6).toInt()
        }
        pilula = view
        runCatching { wm.addView(view, lp) }
        view.alpha = 0f; view.scaleX = 0.85f; view.scaleY = 0.85f
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start()
        handler.postDelayed({ esconderPilula() }, 4000)
    }

    private fun esconderPilula() {
        val p = pilula ?: return
        pilula = null
        p.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setDuration(140)
            .withEndAction { runCatching { wm.removeView(p) } }.start()
    }

    private fun alturaBarra(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(28).toInt()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DESLIGAR) {
            PainelPrefs.setAtivo(this, false)
            stopSelf()
            return START_NOT_STICKY
        }
        wm = getSystemService(WindowManager::class.java)
        subirEmPrimeiroPlano()
        if (intent?.action == ACTION_RECRIAR) recriarAlca()
        else if (alca == null && Settings.canDrawOverlays(this)) mostrarAlca()
        return START_STICKY
    }

    /** Recria a alça na posição/lado atuais (após mudar na config). */
    private fun recriarAlca() {
        runCatching { painel?.let { wm.removeView(it) } }; painel = null
        runCatching { alca?.let { wm.removeView(it) } }; alca = null
        if (Settings.canDrawOverlays(this)) mostrarAlca()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { escopo.cancel() }
        runCatching { if (receiversOk) unregisterReceiver(receptor) }
        runCatching { media?.stop() }
        runCatching { casa?.stop(); tv?.stop() }
        runCatching { alca?.let { wm.removeView(it) } }
        runCatching { painel?.let { wm.removeView(it) } }
        runCatching { pilula?.let { wm.removeView(it) } }
        alca = null; painel = null; pilula = null
        super.onDestroy()
    }

    // ---------- primeiro plano (obrigatório p/ overlay sobreviver) ----------

    private fun subirEmPrimeiroPlano() {
        val canal = "painel"
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(canal) == null) {
            nm.createNotificationChannel(
                NotificationChannel(canal, "Painel lateral", NotificationManager.IMPORTANCE_MIN).apply {
                    setShowBadge(false)
                },
            )
        }
        val desligar = PendingIntent.getService(
            this, 1,
            Intent(this, PainelService::class.java).setAction(ACTION_DESLIGAR),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n: Notification = Notification.Builder(this, canal)
            .setSmallIcon(R.drawable.ic_app_fg)
            .setContentTitle("Painel lateral ativo")
            .setContentText("Deslize a alça na borda para abrir")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Desligar", desligar).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(42, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(42, n)
        }
    }

    // ---------- alça discreta (C) ----------

    private fun mostrarAlca() {
        val d = escuro()
        val pino = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(3.5f)
                setColor(if (d) 0x8CFFFFFF.toInt() else 0x73000000)
            }
        }
        // caixa larga em volta para pegar o toque fácil, sem a alça ficar grossa
        val caixa = FrameLayout(this).apply {
            addView(
                pino,
                FrameLayout.LayoutParams(dp(5).toInt(), dp(104).toInt()).apply {
                    gravity = ladoGravity() or Gravity.CENTER_VERTICAL
                },
            )
        }

        val alturaAlca = dp(150).toInt()
        val lp = params().apply {
            width = dp(28).toInt()
            height = alturaAlca
            gravity = ladoGravity() or Gravity.TOP
            y = ((telaAltura() - alturaAlca) * (PainelPrefs.alcaPos(this@PainelService) / 100f))
                .toInt().coerceAtLeast(0)
        }

        var x0 = 0f
        var moveu = false
        caixa.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { x0 = e.rawX; moveu = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - x0
                    val paraDentro = if (ladoEsquerda()) dx > dp(8) else dx < -dp(8)
                    if (paraDentro) { moveu = true; abrirPainel() }
                    true
                }
                MotionEvent.ACTION_UP -> { if (!moveu) abrirPainel(); true }
                else -> false
            }
        }

        alca = caixa
        runCatching { wm.addView(caixa, lp) }
        // impede que o gesto de "voltar" da borda roube o toque na alça
        caixa.post {
            runCatching {
                caixa.systemGestureExclusionRects =
                    listOf(android.graphics.Rect(0, 0, caixa.width, caixa.height))
            }
        }
    }

    // ---------- painel ----------

    private fun abrirPainel() {
        if (painel != null) return
        garantirMedia()
        // Casa/TV só enquanto o painel está aberto (sem polling de fundo)
        runCatching {
            if (casa == null) casa = CasaClient(this)
            if (tv == null) tv = TvHub(this)
            casa?.start(); tv?.ensure()
        }
        alca?.let { it.visibility = View.GONE }

        val d = escuro()
        val colunas = PainelPrefs.colunas(this)
        val larguraPainel = minOf(dp(32) + colunas * dp(88), telaLargura() - dp(44)).toInt()

        val coluna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16).toInt(), dp(16).toInt(), dp(16).toInt(), dp(20).toInt())
        }

        montarConteudo(coluna, d, colunas)

        val scroll = NestedScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(coluna)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                val c = if (ladoEsquerda())
                    floatArrayOf(0f, 0f, dp(24f), dp(24f), dp(24f), dp(24f), 0f, 0f)
                else
                    floatArrayOf(dp(24f), dp(24f), 0f, 0f, 0f, 0f, dp(24f), dp(24f))
                cornerRadii = c
                setColor(corCard(d))
                setStroke(dp(1).toInt(), corLinha(d))
            }
        }

        // engrenagem flutua no canto superior (não ocupa linha, não empurra o conteúdo)
        val raiz = FrameLayout(this).apply {
            addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(
                engrenagem(d),
                FrameLayout.LayoutParams(dp(32).toInt(), dp(32).toInt()).apply {
                    gravity = Gravity.TOP or (if (ladoEsquerda()) Gravity.START else Gravity.END)
                    topMargin = dp(10).toInt()
                    marginStart = dp(12).toInt(); marginEnd = dp(12).toInt()
                },
            )
        }

        val lp = params().apply {
            width = larguraPainel
            height = (telaAltura() * 0.86f).toInt()
            gravity = ladoGravity() or Gravity.CENTER_VERTICAL
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        }

        raiz.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_OUTSIDE) { fecharPainel(); true } else false
        }

        painel = raiz
        runCatching { wm.addView(raiz, lp) }

        // desliza pra dentro
        raiz.post {
            raiz.translationX = if (ladoEsquerda()) -larguraPainel.toFloat() else larguraPainel.toFloat()
            raiz.animate().translationX(0f).setDuration(180).start()
        }
    }

    private fun fecharPainel() {
        runCatching { casa?.stop(); tv?.stop() }
        val p = painel ?: return
        painel = null
        p.animate().translationX(if (ladoEsquerda()) -p.width.toFloat() else p.width.toFloat())
            .setDuration(140)
            .withEndAction {
                runCatching { wm.removeView(p) }
                alca?.visibility = View.VISIBLE
            }.start()
    }

    private fun montarConteudo(col: LinearLayout, d: Boolean, colunas: Int) {
        // bateria (reaproveita o desenho do widget, mas na cor do tema: sem pílula escura)
        runCatching {
            val trilho = if (d) 0x2BFFFFFF else 0x22000000
            val bmp = LockWidget.batteryBitmap(this, LockWidget.currentItems(this), 0, trilho, compact = true)
            col.addView(
                ImageView(this).apply {
                    setImageBitmap(bmp)
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(72).toInt()).apply {
                    bottomMargin = dp(12).toInt()
                },
            )
        }

        // atalhos das folhas (Casa / Esportes / Finanças) com os nossos ícones
        col.addView(titulo("Atalhos", d))
        listOf(
            Tile("Casa", resDrawable(R.drawable.ic_sc_casa)) { abrirCasa() },
            Tile("Esportes", resDrawable(R.drawable.ic_sc_esportes)) { abrirMain(MainActivity.OPEN_ESPORTES) },
            Tile("Finanças", resDrawable(R.drawable.ic_sc_financas)) { abrirMain(MainActivity.OPEN_FINANCAS) },
        ).chunked(colunas).forEach { col.addView(linhaDeTiles(it, colunas, d)) }

        // casa rápida (ar / TV direto, sem abrir a folha)
        col.addView(espaco(dp(14).toInt()))
        col.addView(titulo("Casa rápida", d))
        col.addView(linhaCasaRapida(d))

        // apps escolhidos
        val escolhidos = PainelPrefs.apps(this).ifEmpty { PainelPrefs.padraoApps }
            .filter { Launch.isInstalled(this, it) }
        if (escolhidos.isNotEmpty()) {
            col.addView(espaco(dp(14).toInt()))
            col.addView(titulo("Apps", d))
            escolhidos.map { pkg ->
                Tile(nomeApp(pkg), iconeApp(pkg)) { fecharPainel(); Launch.pkg(this, pkg) }
            }.chunked(colunas).forEach { col.addView(linhaDeTiles(it, colunas, d)) }
        }

        // tocando agora (mini player)
        linhaMusica(d)?.let {
            col.addView(espaco(dp(14).toInt()))
            col.addView(titulo("Tocando agora", d))
            col.addView(it)
        }

        // lanterna
        col.addView(espaco(dp(14).toInt()))
        col.addView(tileLanterna(d))

        // ferramentas (nível, bússola, régua)
        col.addView(espaco(dp(8).toInt()))
        col.addView(tileSimples(d, R.drawable.ic_regua, "Ferramentas") { abrirFerramentas() })
    }

    private fun tileSimples(d: Boolean, iconRes: Int, label: String, onClick: () -> Unit): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14).toInt(), dp(12).toInt(), dp(14).toInt(), dp(12).toInt())
            background = fundoToque(d)
            isClickable = true
            setOnClickListener { onClick() }
        }
        tile.addView(
            ImageView(this).apply { setImageDrawable(resDrawable(iconRes)); setColorFilter(corInk(d)) },
            LinearLayout.LayoutParams(dp(24).toInt(), dp(24).toInt()),
        )
        tile.addView(
            TextView(this).apply {
                text = label; setTextColor(corInk(d)); textSize = 14f
                setPadding(dp(12).toInt(), 0, 0, 0)
            },
        )
        return tile
    }

    private fun abrirFerramentas() {
        fecharPainel()
        runCatching {
            startActivity(
                Intent(this, FerramentasActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun linhaMusica(d: Boolean): View? {
        val np = media?.state?.value ?: return null
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10).toInt(), dp(8).toInt(), dp(10).toInt(), dp(8).toInt())
            background = fundoToque(d)
            isClickable = true
            setOnClickListener { fecharPainel(); Launch.pkg(this@PainelService, np.packageName) }
        }
        val capa = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE; cornerRadius = dp(8f); setColor(corChip(d))
            }
        }
        val bmp = runCatching { np.art?.asAndroidBitmap() }.getOrNull()
        if (bmp != null) capa.setImageBitmap(bmp) else capa.setImageDrawable(iconeApp(np.packageName))
        row.addView(capa, LinearLayout.LayoutParams(dp(40).toInt(), dp(40).toInt()))

        val textos = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textos.addView(
            TextView(this).apply {
                text = np.title.ifBlank { nomeApp(np.packageName) }
                setTextColor(corInk(d)); textSize = 14f; maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            },
        )
        if (np.artist.isNotBlank()) textos.addView(
            TextView(this).apply {
                text = np.artist; setTextColor(corSub(d)); textSize = 12f; maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            },
        )
        row.addView(
            textos,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10).toInt(); marginEnd = dp(4).toInt()
            },
        )

        var tocando = np.playing
        val playPause = ImageView(this).apply {
            setImageDrawable(resDrawable(if (tocando) R.drawable.ic_pause else R.drawable.ic_play))
            setColorFilter(corInk(d))
            setPadding(dp(6).toInt(), dp(6).toInt(), dp(6).toInt(), dp(6).toInt())
            isClickable = true
            setOnClickListener {
                media?.playPause()
                tocando = !tocando
                setImageDrawable(resDrawable(if (tocando) R.drawable.ic_pause else R.drawable.ic_play))
            }
        }
        val proxima = ImageView(this).apply {
            setImageDrawable(resDrawable(R.drawable.ic_next)); setColorFilter(corInk(d))
            setPadding(dp(6).toInt(), dp(6).toInt(), dp(6).toInt(), dp(6).toInt())
            isClickable = true
            setOnClickListener { media?.next() }
        }
        row.addView(playPause, LinearLayout.LayoutParams(dp(34).toInt(), dp(34).toInt()))
        row.addView(proxima, LinearLayout.LayoutParams(dp(34).toInt(), dp(34).toInt()))
        return row
    }

    // ---------- peças de UI ----------

    private class Tile(val label: String, val icon: Drawable?, val onClick: () -> Unit)

    private fun linhaDeTiles(tiles: List<Tile>, colunas: Int, d: Boolean): View {
        val linha = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4).toInt(), 0, dp(4).toInt())
        }
        tiles.forEach { t ->
            val cel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4).toInt(), dp(8).toInt(), dp(4).toInt(), dp(8).toInt())
                background = fundoToque(d)
                isClickable = true
                setOnClickListener { t.onClick() }
                addView(
                    ImageView(this@PainelService).apply { setImageDrawable(t.icon) },
                    LinearLayout.LayoutParams(dp(44).toInt(), dp(44).toInt()),
                )
                addView(
                    TextView(this@PainelService).apply {
                        text = t.label
                        setTextColor(corSub(d))
                        textSize = 10.5f
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER
                        setPadding(0, dp(4).toInt(), 0, 0)
                    },
                )
            }
            linha.addView(cel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(3).toInt(); marginEnd = dp(3).toInt()
            })
        }
        // completa a linha com células vazias p/ não esticar as existentes
        repeat(colunas - tiles.size) {
            linha.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        }
        return linha
    }

    private var tileLanternaView: LinearLayout? = null
    private fun tileLanterna(d: Boolean): View {
        Torch.observar(this)
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14).toInt(), dp(12).toInt(), dp(14).toInt(), dp(12).toInt())
            isClickable = true
        }
        val icon = ImageView(this).apply { setImageDrawable(resDrawable(R.drawable.ic_lanterna)) }
        val txt = TextView(this).apply {
            text = "Lanterna"
            setTextColor(corInk(d))
            textSize = 14f
            setPadding(dp(12).toInt(), 0, 0, 0)
        }
        fun pintar() {
            val on = Torch.ligada
            tile.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(16f)
                setColor(if (on) corAccent(d) else corChip(d))
            }
            icon.setColorFilter(if (on) (if (d) Color.BLACK else Color.WHITE) else corInk(d))
            txt.setTextColor(if (on) (if (d) Color.BLACK else Color.WHITE) else corInk(d))
        }
        tile.addView(icon, LinearLayout.LayoutParams(dp(24).toInt(), dp(24).toInt()))
        tile.addView(txt)
        tile.setOnClickListener {
            val on = Torch.alternar(this)
            pintar()
            mostrarPilula(R.drawable.ic_lanterna, "Lanterna", if (on) "ligada" else "desligada")
        }
        pintar()
        tileLanternaView = tile
        return tile
    }

    /** Engrenagem pequena, flutua no canto do painel. */
    private fun engrenagem(d: Boolean): View = ImageView(this).apply {
        setImageDrawable(resDrawable(R.drawable.ic_config))
        setColorFilter(corSub(d))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10f)
            setColor(corChip(d))
        }
        setPadding(dp(6).toInt(), dp(6).toInt(), dp(6).toInt(), dp(6).toInt())
        isClickable = true
        setOnClickListener { abrirConfig() }
    }

    private fun titulo(t: String, d: Boolean) = TextView(this).apply {
        text = t.uppercase()
        setTextColor(corSub(d))
        textSize = 9.5f
        letterSpacing = 0.08f
        setPadding(dp(4).toInt(), 0, 0, dp(6).toInt())
    }

    private fun espaco(h: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h)
    }

    private fun fundoToque(d: Boolean) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(16f)
        setColor(corChip(d))
    }

    /** Controles diretos do ar e da TV (sem abrir a folha da Casa). */
    private fun linhaCasaRapida(d: Boolean): View {
        fun pill(texto: String, onClick: () -> Unit) = TextView(this).apply {
            text = texto
            setTextColor(corInk(d)); textSize = 13f; gravity = Gravity.CENTER; maxLines = 1
            setPadding(0, dp(11).toInt(), 0, dp(11).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE; cornerRadius = dp(12f); setColor(corChip(d))
            }
            isClickable = true
            setOnClickListener { runCatching { onClick() } }
        }
        fun linha(vararg pills: View) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3).toInt(), 0, dp(3).toInt())
            pills.forEach {
                addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(3).toInt(); marginEnd = dp(3).toInt()
                })
            }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                linha(
                    pill("Ar") { casa?.send("/ac?power=toggle") },
                    pill("TV") { tv?.lgPower() },
                ),
            )
            addView(
                linha(
                    pill("Vol −") { tv?.lg?.volumeDown() },
                    pill("Vol +") { tv?.lg?.volumeUp() },
                ),
            )
        }
    }

    // ---------- ações ----------

    private fun abrirConfig() {
        fecharPainel()
        runCatching {
            startActivity(
                Intent(this, PainelConfigActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun abrirCasa() {
        fecharPainel()
        runCatching {
            startActivity(
                Intent(this, CasaOverlayActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun abrirMain(acao: String) {
        fecharPainel()
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(acao)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    // ---------- apps ----------

    private fun nomeApp(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg.substringAfterLast('.'))

    private fun iconeApp(pkg: String): Drawable? = runCatching {
        packageManager.getApplicationIcon(pkg)
    }.getOrNull()

    private fun resDrawable(id: Int): Drawable? = runCatching {
        androidx.core.content.ContextCompat.getDrawable(this, id)
    }.getOrNull()

    // ---------- cores (Café de dia / Teatro de noite) ----------

    // Decidido: só o modo escuro (Teatro), sempre.
    private fun escuro(): Boolean = true
    private fun corCard(d: Boolean): Int {
        val a = PainelPrefs.alpha(this)
        return (a shl 24) or (if (d) 0x272A30 else 0xF3EFE6)
    }
    private fun corInk(d: Boolean) = if (d) 0xFFF0F1F3.toInt() else 0xFF22201C.toInt()
    private fun corSub(d: Boolean) = if (d) 0xFFA6ABB5.toInt() else 0xFF6B655A.toInt()
    private fun corLinha(d: Boolean) = if (d) 0xFF343842.toInt() else 0xFFDED7C8.toInt()
    private fun corChip(d: Boolean) = if (d) 0xFF343945.toInt() else 0xFFE7E1D4.toInt()
    private fun corAccent(d: Boolean) = if (d) 0xFFFFCF4A.toInt() else 0xFFC8372D.toInt()

    // ---------- janela / medidas ----------

    private fun params() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        android.graphics.PixelFormat.TRANSLUCENT,
    )

    private fun ladoEsquerda() = PainelPrefs.lado(this) == "start"
    private fun ladoGravity() = if (ladoEsquerda()) Gravity.START else Gravity.END

    private fun telaLargura(): Float = resources.displayMetrics.widthPixels.toFloat()
    private fun telaAltura(): Float = resources.displayMetrics.heightPixels.toFloat()

    private fun dp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
    private fun dp(v: Int) = dp(v.toFloat())

    companion object {
        const val ACTION_DESLIGAR = "br.joao.launcher.PAINEL_DESLIGAR"
        const val ACTION_RECRIAR = "br.joao.launcher.PAINEL_RECRIAR"

        /** Liga o painel se estiver habilitado e com permissão de overlay. */
        fun garantir(ctx: Context) {
            if (!PainelPrefs.ativo(ctx)) return
            if (!Settings.canDrawOverlays(ctx)) return
            ctx.startForegroundService(Intent(ctx, PainelService::class.java))
        }
    }
}

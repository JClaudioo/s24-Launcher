package br.joao.launcher.ilha

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import br.joao.launcher.LauncherApp
import br.joao.launcher.MainActivity
import br.joao.launcher.data.Game
import br.joao.launcher.data.GameState
import br.joao.launcher.data.Jogos
import br.joao.launcher.data.SpAlerts
import br.joao.launcher.data.Sport
import br.joao.launcher.data.SystemActions
import br.joao.launcher.media.MediaMonitor
import br.joao.launcher.media.NowPlaying
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

/**
 * Ilha em volta da câmera: à esquerda o placar dos jogos seguidos (rodízio de 5 s), à direita a música.
 * É um serviço de acessibilidade porque só ele desenha por cima da barra de status e recebe o toque ali.
 * Não lê nada da tela (não pede o conteúdo das janelas): só usa a camada de desenho.
 */
class IlhaService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var wm: WindowManager
    private lateinit var media: MediaMonitor
    private val dono = DonoDaJanela()

    private var esquerda: ComposeView? = null
    private var direita: ComposeView? = null
    private var painel: ComposeView? = null

    // estado que as telas da ilha desenham
    private val jogosSeg = mutableStateOf<List<Game>>(emptyList())
    private val rodizio = mutableStateOf(0)
    private val aviso = mutableStateOf<Aviso?>(null)
    private val musica = mutableStateOf<NowPlaying?>(null)
    private val painelAberto = mutableStateOf<String?>(null)   // null | "jogos" | "musica"
    private val mostraEsq = mutableStateOf(false)
    private val mostraDir = mutableStateOf(false)
    private var deitado = false

    private val vistos = HashMap<String, Triple<GameState, String, String>>()
    private var avisoJob: Job? = null

    private val app get() = application as LauncherApp

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WindowManager::class.java)
        dono.criar()
        media = MediaMonitor(this)
        media.start()
        deitado = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        montarJanelas()

        // música (vem do mesmo acesso a notificações que o launcher já tem)
        scope.launch { media.state.collect { musica.value = it; atualizarVisibilidade() } }
        // jogos: cada vez que a lista do dia muda (pelo launcher ou pela própria ilha)
        scope.launch { app.jogos.state.collect { aoMudarJogos() } }
        scope.launch { app.seguidos.ids.collect { aoMudarJogos() } }
        // rodízio a cada 5 s quando há 2 ou mais seguidos ao vivo
        scope.launch {
            while (true) {
                delay(5000)
                if (jogosSeg.value.count { it.state == GameState.LIVE } > 1) rodizio.value++
            }
        }
        scope.launch { lacoDosPlacares() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        deitado = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        // a tela pode ter mudado de largura: recoloca as pílulas em volta da câmera
        removerJanelas()
        montarJanelas()
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { media.stop() }
        removerJanelas()
        dono.destruir()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ janelas

    private fun alturaBarra(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else (32 * resources.displayMetrics.density).toInt()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun params(w: Int, h: Int, gravity: Int, x: Int, y: Int, focoFora: Boolean = false) =
        WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (focoFora) WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH else 0),
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            this.x = x
            this.y = y
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

    private fun novaView(conteudo: @androidx.compose.runtime.Composable () -> Unit): ComposeView =
        ComposeView(this).apply {
            setViewTreeLifecycleOwner(dono)
            setViewTreeSavedStateRegistryOwner(dono)
            setContent(conteudo)
        }

    private fun montarJanelas() {
        val largura = wm.currentWindowMetrics.bounds.width()
        val h = alturaBarra()
        val meio = largura / 2
        val folga = dp(14)   // espaço em volta da câmera
        // a pílula da esquerda não pode passar do relógio da barra ("18:00" ocupa uns 64 dp a partir da borda)
        val maxEsq = ((meio - folga - dp(66)) / resources.displayMetrics.density).coerceAtLeast(60f).dp

        val esq = novaView {
            if (mostraEsq.value) ChipJogos(
                jogos = jogosSeg.value.filter { it.state == GameState.LIVE },
                indice = rodizio.value,
                aviso = aviso.value,
                maxLargura = maxEsq,
                onClick = { abrirPainel("jogos") },
            )
        }
        // encostada na câmera pelo lado esquerdo (gravidade à direita: x = distância da borda direita)
        wm.addView(esq, params(WindowManager.LayoutParams.WRAP_CONTENT, h, Gravity.TOP or Gravity.END, meio + folga, 0))
        esquerda = esq

        val dir = novaView {
            if (mostraDir.value) ChipMusica(np = musica.value, onClick = { abrirPainel("musica") })
        }
        wm.addView(dir, params(WindowManager.LayoutParams.WRAP_CONTENT, h, Gravity.TOP or Gravity.START, meio + folga, 0))
        direita = dir

        atualizarVisibilidade()
    }

    private fun removerJanelas() {
        fecharPainel()
        listOf(esquerda, direita).forEach { v -> v?.let { runCatching { wm.removeView(it) } } }
        esquerda = null
        direita = null
    }

    private fun atualizarVisibilidade() {
        // A janela fica sempre lá; quando não tem o que mostrar, o Compose não desenha nada
        // (largura zero). Assim a animação das barrinhas para e a janela não fica se redesenhando.
        val pode = !deitado
        val temJogo = jogosSeg.value.any { it.state == GameState.LIVE } || aviso.value != null
        val temMusica = musica.value?.playing == true
        mostraEsq.value = pode && temJogo
        mostraDir.value = pode && temMusica
        if (!pode) fecharPainel()
    }

    private fun abrirPainel(qual: String) {
        if (painel != null) {
            val mesmo = painelAberto.value == qual
            fecharPainel()
            if (mesmo) return
        }
        painelAberto.value = qual
        val largura = wm.currentWindowMetrics.bounds.width()
        val v = novaView {
            when (painelAberto.value) {
                "jogos" -> PainelJogos(
                    jogos = jogosSeg.value,
                    seguidos = app.seguidos,
                    abrirJogo = { g ->
                        fecharPainel()
                        SystemActions.googleSearch(this, Jogos.searchQuery(g))
                    },
                    verTodos = {
                        fecharPainel()
                        startActivity(
                            Intent(this, MainActivity::class.java).putExtra(SpAlerts.EXTRA_OPEN_JOGOS, true)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        )
                    },
                )
                "musica" -> PainelMusica(
                    np = musica.value,
                    playPause = { media.playPause() },
                    next = { media.next() },
                    previous = { media.previous() },
                    abrirApp = {
                        fecharPainel()
                        media.openApp()?.let { br.joao.launcher.data.Launch.pkg(this, it) }
                    },
                )
            }
        }
        // toque fora do painel fecha
        v.setOnTouchListener { _, ev ->
            if (ev.action == MotionEvent.ACTION_OUTSIDE) {
                fecharPainel()
                true
            } else {
                false
            }
        }
        wm.addView(v, params((largura * 0.92).toInt(), WindowManager.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, alturaBarra() + dp(4), focoFora = true))
        painel = v
    }

    private fun fecharPainel() {
        painel?.let { runCatching { wm.removeView(it) } }
        painel = null
        painelAberto.value = null
    }

    // ------------------------------------------------------------------ jogos

    private fun aoMudarJogos() {
        val dia = app.jogos.cached(Jogos.today())
        val seg = app.seguidos.de(dia?.games.orEmpty())
        // lembrete 15 min antes (também quando o launcher não abriu hoje)
        dia?.let { runCatching { br.joao.launcher.data.Lembretes.agendar(this, it.games, app.seguidos) } }
        verAvisos(seg)
        jogosSeg.value = seg
        atualizarVisibilidade()
    }

    /**
     * Com jogo seguido rolando (ou começando), busca só as ligas desses jogos a cada 30 s.
     * Sem nada seguido rolando, só confere a lista do dia de vez em quando.
     */
    private suspend fun lacoDosPlacares() {
        while (true) {
            val dia = Jogos.today()
            // lista do dia inteira: no máximo 1 vez por hora pela ilha (o launcher atualiza quando está na tela)
            val lista = app.jogos.cached(dia)
            if (lista == null || System.currentTimeMillis() - lista.at > 60 * 60_000L) runCatching { app.jogos.load(dia, force = true) }
            val seg = app.seguidos.de(app.jogos.cached(dia)?.games.orEmpty())
            val agora = ZonedDateTime.now(Jogos.zone)
            val quentes = seg.filter {
                it.state == GameState.LIVE ||
                    (it.state == GameState.PRE && it.start.isBefore(agora.plusMinutes(2)) && it.start.isAfter(agora.minusHours(4)))
            }
            if (quentes.isNotEmpty()) {
                val frescos = withContext(Dispatchers.IO) {
                    quentes.map { it.league }.distinct().flatMap { l -> runCatching { Jogos.fetchLeague(l, dia) }.getOrDefault(emptyList()) }
                }
                app.jogos.patch(dia, frescos)
                delay(30_000)
            } else {
                // próximo jogo seguido: acorda 1 min antes (no máximo a cada 10 min)
                val prox = seg.filter { it.state == GameState.PRE }.minOfOrNull { it.start.toInstant().toEpochMilli() }
                val espera = prox?.let { (it - System.currentTimeMillis() - 60_000).coerceIn(30_000, 600_000) } ?: 600_000
                delay(espera)
            }
        }
    }

    /** Começou, gol (futebol), set/game (vôlei e tênis de mesa) e fim: pisca a ilha e manda a notificação. */
    private fun verAvisos(seg: List<Game>) {
        for (g in seg) {
            val antes = vistos[g.id]
            vistos[g.id] = Triple(g.state, g.a.score, g.b.score)
            if (antes == null) continue
            val placar = if (g.isEvent) "" else "${g.a.score.ifBlank { "0" }}–${g.b.score.ifBlank { "0" }}"
            var curto = ""
            var titulo = ""
            if (antes.first == GameState.PRE && g.state == GameState.LIVE) {
                curto = "COMEÇOU"
                titulo = if (g.isEvent) "Começou: ${g.a.name} · ${g.b.name}" else "Começou: ${g.a.name} × ${g.b.name}"
            } else if (antes.first != GameState.POST && g.state == GameState.POST) {
                curto = "FIM $placar".trim()
                titulo = if (g.isEvent) "Fim: ${g.a.name} · ${g.b.name}" else "Fim: ${g.a.name} $placar ${g.b.name}"
            } else if (g.state == GameState.LIVE && (antes.second != g.a.score || antes.third != g.b.score)) {
                val subiuA = (g.a.score.toIntOrNull() ?: 0) > (antes.second.toIntOrNull() ?: 0)
                val subiuB = (g.b.score.toIntOrNull() ?: 0) > (antes.third.toIntOrNull() ?: 0)
                val quem = if (subiuA) g.a else if (subiuB) g.b else null
                if (quem != null && g.sport == Sport.FUTEBOL) {
                    curto = "GOL · ${quem.abbr} $placar"
                    val autor = g.scorers.lastOrNull().orEmpty()
                    titulo = (if (Jogos.isSaoPaulo(quem.name)) "GOL DO SÃO PAULO! " else "Gol do ${quem.name} · ") + placar +
                        if (autor.isNotBlank()) " · $autor" else ""
                } else if (quem != null && (g.sport == Sport.VOLEI || g.sport == Sport.PRAIA || g.sport == Sport.MESA)) {
                    curto = "${if (g.sport == Sport.MESA) "GAME" else "SET"} · ${quem.abbr} $placar"
                    titulo = "${if (g.sport == Sport.MESA) "Game" else "Set"} para ${quem.name} · ${g.a.name} $placar ${g.b.name}"
                }
            }
            if (curto.isEmpty()) continue
            mostrarAviso(Aviso(curto, g))
            // o São Paulo já tem as notificações dele (SpAlerts); os outros seguidos ganham aqui
            if (!(g.isSaoPaulo && g.sport == Sport.FUTEBOL)) SpAlerts.postSeguido(this, g.id, titulo, "${g.comp} · toque para ver os jogos")
        }
    }

    private fun mostrarAviso(a: Aviso) {
        aviso.value = a
        atualizarVisibilidade()
        avisoJob?.cancel()
        avisoJob = scope.launch {
            delay(4500)
            aviso.value = null
            atualizarVisibilidade()
        }
    }
}

data class Aviso(val texto: String, val jogo: Game)

/** Dono do ciclo de vida das janelas da ilha (o Compose precisa de um fora de uma tela comum). */
private class DonoDaJanela : LifecycleOwner, SavedStateRegistryOwner {
    private val registro = LifecycleRegistry(this)
    private val salvo = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registro
    override val savedStateRegistry: SavedStateRegistry get() = salvo.savedStateRegistry

    fun criar() {
        salvo.performRestore(null as Bundle?)
        registro.currentState = Lifecycle.State.RESUMED
    }

    fun destruir() {
        registro.currentState = Lifecycle.State.DESTROYED
    }
}

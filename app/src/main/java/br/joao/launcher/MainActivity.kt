@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package br.joao.launcher

import android.Manifest
import android.content.Intent
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.text.InputType
import android.widget.EditText
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.lifecycleScope
import br.joao.launcher.data.AppEntry
import br.joao.launcher.data.AppRepository
import br.joao.launcher.data.BatteryMonitor
import br.joao.launcher.data.CasaClient
import br.joao.launcher.data.Launch
import br.joao.launcher.data.SystemActions
import br.joao.launcher.data.AndroidTvRemote
import br.joao.launcher.data.TvHub
import br.joao.launcher.ui.TvActions
import br.joao.launcher.data.WeatherRepository
import br.joao.launcher.data.WeatherState
import br.joao.launcher.media.MediaMonitor
import br.joao.launcher.ui.CasaActions
import br.joao.launcher.ui.CasaSheet
import br.joao.launcher.ui.DockItem
import br.joao.launcher.ui.DrawerActions
import br.joao.launcher.ui.DrawerScreen
import br.joao.launcher.ui.HomeActions
import br.joao.launcher.ui.HomeScreen
import br.joao.launcher.ui.JogosSheet
import br.joao.launcher.data.Jogos
import br.joao.launcher.data.JogosRepository
import br.joao.launcher.data.SpAlerts
import br.joao.launcher.widget.LockWidget
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import br.joao.launcher.data.KnownApps
import br.joao.launcher.widget.LauncherWidgetHost
import br.joao.launcher.widget.WidgetPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

class MainActivity : ComponentActivity() {

    private lateinit var appsRepo: AppRepository
    private lateinit var batteries: BatteryMonitor
    private lateinit var media: MediaMonitor
    private lateinit var weatherRepo: WeatherRepository
    private lateinit var casa: CasaClient
    private lateinit var tv: TvHub
    private lateinit var widgetManager: AppWidgetManager
    private lateinit var widgetHost: LauncherWidgetHost
    private var homeWidgetView by mutableStateOf<AppWidgetHostView?>(null)
    private val reqPickWidget = 1011
    private val reqConfigWidget = 1012

    private var drawerOpen by mutableStateOf(false)
    /** Tela visível (entre onResume e onPause): só aí a troca de página é animada. */
    private var resumed = false
    /** Voltou de tela apagada/outro app: vai direto para a tela inicial, sem animação. */
    private var snapHome = false
    private var casaOpen by mutableStateOf(false)
    /** Página inicial do Casa quando aberto por atalho: hub / ar / tv / alarmes. */
    private var casaInicio by mutableStateOf("hub")
    /** Aberto por atalho do Edge: mostra só a tela pedida e fecha ao sair (não mostra a home do launcher). */
    private var shortcutMode by mutableStateOf(false)
    private var jogosOpen by mutableStateOf(false)
    // Finanças: painel aberto e se abriu direto no "Novo gasto" (toque longo na pílula)
    private var finOpen by mutableStateOf(false)
    private var finLancar by mutableStateOf(false)
    private val finRepo by lazy { br.joao.launcher.data.FinancasRepository(applicationContext) }
    private val jogosRepo: JogosRepository get() = (application as LauncherApp).jogos
    private var apps by mutableStateOf<List<AppEntry>>(emptyList())
    private var weather by mutableStateOf<WeatherState?>(null)
    private var mediaAccess by mutableStateOf(false)
    private var dock by mutableStateOf<List<DockItem>>(emptyList())
    private var lastWeather = 0L

    private val btPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        batteries.restart()
    }

    /** Primeira abertura: Bluetooth (baterias) e notificações (avisos do São Paulo) de uma vez. */
    private val startPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        batteries.restart()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            // visual claro: ícones escuros na barra de status e na de navegação
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        val app = application as LauncherApp
        appsRepo = AppRepository(this)
        batteries = app.batteries
        media = MediaMonitor(this)
        weatherRepo = app.weather
        weather = weatherRepo.cached()
        casa = CasaClient(this)
        tv = TvHub(this)
        widgetManager = AppWidgetManager.getInstance(this)
        widgetHost = LauncherWidgetHost(applicationContext)

        val missing = listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) startPermissions.launch(missing.toTypedArray())

        // Painel lateral: religa sozinho quando o launcher abre (se já estiver ligado)
        br.joao.launcher.painel.PainelService.garantir(this)

        // Jogos: cada carga de hoje marca (ou atualiza) os avisos do jogo do São Paulo
        SpAlerts.ensureChannel(this)
        SpAlerts.scheduleDaily(this)
        jogosRepo.onToday = { day ->
            SpAlerts.plan(this, day.games)
            // lembrete 15 min antes de cada jogo seguido
            br.joao.launcher.data.Lembretes.agendar(this, day.games, (application as LauncherApp).seguidos)
        }
        if (intent?.getBooleanExtra(SpAlerts.EXTRA_OPEN_JOGOS, false) == true) jogosOpen = true
        applyShortcutIntent(intent)

        setContent {
            var now by remember { mutableStateOf(LocalDateTime.now()) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = LocalDateTime.now()
                    delay(1000L - (System.currentTimeMillis() % 1000L))
                }
            }
            val battery by batteries.items.collectAsState()
            // Mantém os widgets de bateria (tela inicial e bloqueio) em dia quando o nível muda
            LaunchedEffect(battery) {
                runCatching { br.joao.launcher.widget.BatteryWidget.updateAll(this@MainActivity) }
                runCatching { LockWidget.updateAll(this@MainActivity) }
            }
            val playing by media.state.collectAsState()
            val casaState by casa.state.collectAsState()
            val tvState by tv.state.collectAsState()
            val jogosHoje by jogosRepo.state.collectAsState()
            val segIds by (application as LauncherApp).seguidos.ids.collectAsState()
            val seguidoAoVivo = remember(jogosHoje, segIds) {
                val seg = (application as LauncherApp).seguidos
                jogosHoje?.games?.any { it.state == br.joao.launcher.data.GameState.LIVE && seg.segue(it) } == true
            }
            // Card Jogos: confere a cada 30 s se precisa buscar de novo (só busca de fato quando está velho:
            // 45 s com jogo ao vivo, 10 min sem) e só com a tela inicial visível
            LaunchedEffect(Unit) {
                while (true) {
                    if (resumed && !jogosOpen) runCatching { jogosRepo.load(Jogos.today()) }
                    delay(30_000L)
                }
            }

            BackHandler(enabled = drawerOpen) { drawerOpen = false }
            BackHandler(enabled = casaOpen) { casaOpen = false }
            BackHandler(enabled = jogosOpen) { jogosOpen = false }
            BackHandler(enabled = finOpen) { finOpen = false }

            Box(Modifier.fillMaxSize()) {
                Image(
                    // versão clareada do papel de parede (o original escuro continua sendo o do sistema e do bloqueio)
                    painterResource(R.drawable.wallpaper_claro),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // Duas páginas: tela inicial (0) e todos os apps (1), trocadas deslizando para o lado
                if (!shortcutMode) {
                val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 2 })
                // drawerOpen = "estou na página de apps": abrir/fechar por botão ou gesto move a página
                LaunchedEffect(drawerOpen) {
                    val target = if (drawerOpen) 1 else 0
                    val snap = snapHome || !resumed
                    snapHome = false
                    if (pager.currentPage != target) {
                        if (snap) pager.scrollToPage(target) else pager.animateScrollToPage(target)
                    }
                }
                LaunchedEffect(pager) {
                    androidx.compose.runtime.snapshotFlow { pager.settledPage }.collect { drawerOpen = it == 1 }
                }
                androidx.compose.foundation.pager.HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                ) { page ->
                    if (page == 0) {
                        HomeScreen(
                            now = now,
                            weather = weather,
                            batteries = battery,
                            casa = casaState,
                            jogos = jogosHoje,
                            seguidoAoVivo = seguidoAoVivo,
                            dock = dock,
                            widgetView = homeWidgetView,
                            actions = homeActions(),
                        )
                    } else {
                        DrawerScreen(apps, drawerActions(), visible = pager.currentPage == 1)
                    }
                }
                }
                // Fecha a Activity quando aberta por atalho e a tela foi fechada (volta pra home da Samsung)
                LaunchedEffect(shortcutMode, casaOpen, jogosOpen, finOpen) {
                    if (shortcutMode && !casaOpen && !jogosOpen && !finOpen) this@MainActivity.finish()
                }
                // Cartão Casa (Echo Show): sobe de baixo ao tocar no widget
                AnimatedVisibility(
                    visible = casaOpen,
                    enter = slideInVertically(tween(260)) { it / 3 } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180)),
                ) {
                    CasaSheet(casaState, playing, casaActions(), tvState, tvActions(), casaInicio) { casaOpen = false }
                }
                // Tela Jogos: abre pelo card da tela inicial ou pela notificação do São Paulo
                AnimatedVisibility(
                    visible = jogosOpen,
                    enter = slideInVertically(tween(260)) { it / 3 } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180)),
                ) {
                    JogosSheet(jogosRepo, (application as LauncherApp).seguidos, (application as LauncherApp).extras, close = { jogosOpen = false }, openGame = { SystemActions.googleSearch(this@MainActivity, Jogos.searchQuery(it)) })
                }
                // Finanças: resumo do mês e lançamento rápido (dados ficam no app Finanças)
                AnimatedVisibility(
                    visible = finOpen,
                    enter = slideInVertically(tween(260)) { it / 3 } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180)),
                ) {
                    br.joao.launcher.ui.FinancasSheet(
                        finRepo,
                        comecarLancando = finLancar,
                        close = { finOpen = false },
                        abrirApp = { finOpen = false; if (!Launch.pkg(this@MainActivity, br.joao.launcher.data.Financas.PKG)) toast("O app Finanças não está instalado") },
                        toast = { toast(it) },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { widgetHost.startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { widgetHost.stopListening() }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        apps = appsRepo.load()
        dock = dockItems()
        buildHomeWidget()
        batteries.start()
        mediaAccess = media.hasAccess()
        media.start()
        refreshWeather()
        casa.start()
        // Aberto por atalho do Edge (Casa): garante dados da TV e do ar
        if (casaOpen) { tv.ensure(); lifecycleScope.launch { runCatching { casa.refresh(ac = true) } } }
        // próximo jogo, posição na tabela e resumo de ontem (no máximo a cada 3 h)
        lifecycleScope.launch { runCatching { (application as LauncherApp).extras.carregar() } }
    }

    override fun onPause() {
        super.onPause()
        // tela apagada ou outro app por cima: na volta, sempre a tela inicial (página 1)
        resumed = false
        snapHome = true
        drawerOpen = false
        casaOpen = false
        jogosOpen = false
        finOpen = false
        casa.stop()
        tv.stop()
    }

    override fun onDestroy() {
        media.stop()
        super.onDestroy()
    }

    /** Botão "home" com o launcher já aberto: fecha a gaveta. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        drawerOpen = false
        casaOpen = false
        jogosOpen = intent.getBooleanExtra(SpAlerts.EXTRA_OPEN_JOGOS, false)
        applyShortcutIntent(intent)
    }

    private fun refreshWeather() {
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastWeather < 20 * 60 * 1000L && weather != null) return
        lastWeather = nowMs
        lifecycleScope.launch {
            weatherRepo.refresh()?.let {
                weather = it
                LockWidget.updateAll(this@MainActivity)
            }
        }
    }

    /** 5 pacotes padrão do dock (enquanto o usuário não escolhe). "" = slot a escolher. */
    private fun defaultDockPkgs(): List<String> = listOf(
        listOf("com.samsung.android.dialer", "com.google.android.dialer"),
        listOf("com.whatsapp", "com.whatsapp.w4b"),
        listOf("com.instagram.android"),
        listOf("com.twitter.android"),
        listOf("com.sec.android.app.camera", "com.google.android.GoogleCamera"),
    ).map { opts -> opts.firstOrNull { Launch.isInstalled(this, it) } ?: "" }

    private fun dockItems(): List<DockItem> {
        val saved = WidgetPrefs.dock(this)
        val pkgs = if (saved.isEmpty()) defaultDockPkgs() else saved
        return pkgs.mapIndexed { index, pkg ->
            val entry = apps.firstOrNull { it.packageName == pkg }
            if (pkg.isBlank() || entry == null) {
                DockItem("Escolher app", "plus", onClick = { pickDockApp(index) }, onLong = { pickDockApp(index) })
            } else {
                val glyph = entry.glyph ?: KnownApps.glyphs[pkg] ?: "grid"
                DockItem(entry.label, glyph, onClick = { Launch.pkg(this, pkg) }, onLong = { pickDockApp(index) })
            }
        }
    }

    /** Toque longo num espaço do dock: escolhe qual app fica ali. */
    private fun pickDockApp(index: Int) {
        val list = apps.sortedBy { it.label.lowercase(java.util.Locale("pt", "BR")) }
        if (list.isEmpty()) { toast("Nenhum app para escolher"); return }
        val labels = list.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("App para este espaço do dock")
            .setItems(labels) { _, i ->
                val cur = (WidgetPrefs.dock(this).ifEmpty { defaultDockPkgs() }).toMutableList()
                while (cur.size <= index) cur.add("")
                cur[index] = list[i].packageName
                WidgetPrefs.setDock(this, cur)
                dock = dockItems()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ------------------------------------------------------------------ Widgets na tela inicial

    /** Monta (ou limpa) a view do widget fixado na zona de widget. */
    private fun buildHomeWidget() {
        val id = WidgetPrefs.widgetId(this)
        if (id < 0) { homeWidgetView = null; return }
        val info = widgetManager.getAppWidgetInfo(id)
        if (info == null) { WidgetPrefs.clearWidget(this); homeWidgetView = null; return }
        val view = widgetHost.createView(applicationContext, id, info)
        view.setAppWidget(id, info)
        view.setOnLongClickListener { confirmRemoveWidget(); true }
        homeWidgetView = view
    }

    /** Zona de widget vazia: abre o seletor de widgets do sistema. */
    private fun addWidget() {
        val id = widgetHost.allocateAppWidgetId()
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            putParcelableArrayListExtra(AppWidgetManager.EXTRA_CUSTOM_INFO, ArrayList<android.os.Parcelable>())
            putParcelableArrayListExtra(AppWidgetManager.EXTRA_CUSTOM_EXTRAS, ArrayList<android.os.Parcelable>())
        }
        runCatching { startActivityForResult(intent, reqPickWidget) }
            .onFailure { widgetHost.deleteAppWidgetId(id); toast("Não consegui abrir a lista de widgets") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        when (requestCode) {
            reqPickWidget -> {
                if (resultCode == RESULT_OK && id >= 0) {
                    val info = widgetManager.getAppWidgetInfo(id)
                    if (info?.configure != null) {
                        runCatching {
                            widgetHost.startAppWidgetConfigureActivityForResult(this, id, 0, reqConfigWidget, null)
                        }.onFailure { saveWidget(id) }
                    } else saveWidget(id)
                } else if (id >= 0) widgetHost.deleteAppWidgetId(id)
            }
            reqConfigWidget -> {
                if (resultCode == RESULT_OK && id >= 0) saveWidget(id)
                else if (id >= 0) widgetHost.deleteAppWidgetId(id)
            }
        }
    }

    private fun saveWidget(id: Int) {
        val old = WidgetPrefs.widgetId(this)
        if (old >= 0 && old != id) widgetHost.deleteAppWidgetId(old)
        WidgetPrefs.setWidgetId(this, id)
        buildHomeWidget()
    }

    private fun confirmRemoveWidget() {
        AlertDialog.Builder(this)
            .setTitle("Remover este widget?")
            .setPositiveButton("Remover") { _, _ ->
                val id = WidgetPrefs.widgetId(this)
                if (id >= 0) widgetHost.deleteAppWidgetId(id)
                WidgetPrefs.clearWidget(this)
                homeWidgetView = null
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun homeActions() = HomeActions(
        playPause = { media.playPause() },
        next = { media.next() },
        previous = { media.previous() },
        like = { media.like() },
        openMusic = {
            val pkg = media.openApp()
            if (pkg == null || !Launch.pkg(this, pkg)) {
                Launch.pkg(this, "com.google.android.apps.youtube.music", "com.spotify.music")
            }
        },
        grantMedia = { grantMediaAccess() },
        search = { SystemActions.search(this) },
        voice = { SystemActions.voiceSearch(this) },
        lens = { if (!SystemActions.lens(this)) toast("Não consegui abrir o Google Lens neste celular") },
        openDrawer = { drawerOpen = true },
        notifications = { SystemActions.expandNotifications(this) },
        openJogos = { jogosOpen = true },
        claude = { SystemActions.claude(this) },
        addWidget = { addWidget() },
        openFinancas = { finLancar = false; finOpen = true },
        lancarFinancas = {
            window.decorView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            finLancar = true
            finOpen = true
        },
        openWeather = { Launch.pkg(this, "com.sec.android.daemonapp", "com.google.android.googlequicksearchbox") },
        casaNight = {
            window.decorView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            // Apaga se a tela do Echo está acesa; acende se está apagada
            lifecycleScope.launch {
                val st = casa.sendNow("/scene?name=night_toggle")
                toast(
                    when {
                        st == null -> "O Echo não respondeu"
                        st.pairing -> "Permita este celular na tela do Echo"
                        st.night -> "Echo no modo noturno"
                        else -> "Echo acordado"
                    },
                )
            }
        },
        openCasa = {
            casaInicio = "hub"
            casaOpen = true
            tv.ensure()
            lifecycleScope.launch { casa.refresh(ac = true) }
        },
    )

    // ------------------------------------------------------------------ Modo Casa (Echo Show)

    private fun casaActions() = CasaActions(
        close = { casaOpen = false },
        acPower = { casa.send("/ac?power=toggle") },
        acMinus = { casa.send("/ac?delta=-1") },
        acPlus = { casa.send("/ac?delta=1") },
        acMode = { casa.send("/ac?mode=next") },
        acSleep = { casa.send("/ac?sleep=toggle") },
        acTurbo = { casa.send("/ac?turbo=toggle") },
        musicPrev = { casa.send("/music?cmd=prev") },
        musicToggle = { casa.send("/music?cmd=toggle") },
        musicNext = { casa.send("/music?cmd=next") },
        musicWake = { casa.send("/music?cmd=wake") },
        acOff = { casa.send("/ac?off=next") },
        timerStart = { min -> casa.send("/timer?start=$min") },
        timerAdd1 = { casa.send("/timer?add=1") },
        timerToggle = { casa.send("/timer?cmd=toggle") },
        timerCancel = { casa.send("/timer?cmd=cancel") },
        timerOther = { askTimerMinutes() },
        volume = { pct -> casa.send("/music?vol=$pct") },
        sceneSleep = { casa.send("/scene?name=sleep"); toast("Echo em modo Dormir") },
        sceneOff = { casa.send("/scene?name=off"); toast("Ar desligado e música do Echo pausada") },
        acTemp = { t -> casa.send("/ac?temp=$t") },
        alarmAdd = { pickAlarm(null) },
        alarmEdit = { a -> pickAlarm(a) },
        alarmToggle = { a -> casa.send("/alarm?id=${a.id}&enabled=${if (a.enabled) 0 else 1}") },
        alarmDelete = { a ->
            AlertDialog.Builder(this)
                .setTitle("Apagar o despertador das ${a.time}?")
                .setPositiveButton("Apagar") { _, _ -> casa.send("/alarm?id=${a.id}&delete=1") }
                .setNegativeButton("Cancelar", null)
                .show()
        },
    )

    // ------------------------------------------------------------------ TV (direto do celular)

    private fun tvActions() = TvActions(
        ensure = { tv.ensure() },
        lgPower = { tv.lgPower() },
        lgButton = { tv.lg.button(it) },
        lgVolUp = { tv.lg.volumeUp() },
        lgVolDown = { tv.lg.volumeDown() },
        lgMute = { tv.lg.setMute(!tv.state.value.lgMuted) },
        lgInput = { tv.lg.input(it) },
        lgKeyboard = { askText("Escrever na TV LG") { text, enter -> tv.lg.typeText(text, enter) } },
        boxKey = { tv.box.key(it) },
        boxApp = { tv.box.launch(it) },
        boxAllApps = { tv.box.allApps() },
        boxPair = { pairBox() },
        boxKeyboard = {
            askText("Escrever na TV box") { text, enter ->
                tv.box.typeText(text)
                if (enter) tv.box.key(AndroidTvRemote.KEY_ENTER)
            }
        },
        sleep = { tv.setSleep(it) },
    )

    /** Pareamento da TV box: pede o código e mostra o campo para digitar o que apareceu na TV. */
    private fun pairBox() {
        tv.box.startPairing()
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            hint = "código de 6 caracteres"
            filters = arrayOf<android.text.InputFilter>(android.text.InputFilter.LengthFilter(6), android.text.InputFilter.AllCaps())
        }
        AlertDialog.Builder(this)
            .setTitle("Parear a TV box")
            .setMessage("Apareceu um código na TV. Digite aqui (letras e números).")
            .setView(field)
            .setPositiveButton("Parear") { _, _ ->
                tv.submitBoxCode(field.text.toString()) { ok ->
                    toast(if (ok) "TV box pareada" else (tv.box.error ?: "Não deu certo. Tente de novo."))
                }
            }
            .setNegativeButton("Cancelar") { _, _ -> tv.box.cancelPairing() }
            .show()
    }

    /** Teclado da TV: escreve no campo aberto (busca, login...). "Enviar" aperta OK/Buscar no fim. */
    private fun askText(title: String, send: (String, Boolean) -> Unit) {
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT
            hint = "abra um campo de texto na TV antes"
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(field)
            .setPositiveButton("Enviar") { _, _ -> send(field.text.toString(), true) }
            .setNeutralButton("Só escrever") { _, _ -> send(field.text.toString(), false) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /**
     * Novo despertador (a == null) ou editar um: escolhe a hora e depois os dias.
     * Nenhum dia marcado = toca só uma vez.
     */
    private fun pickAlarm(a: br.joao.launcher.data.EchoAlarm?) {
        val h0 = a?.hour ?: 6
        val m0 = a?.minute ?: 30
        android.app.TimePickerDialog(this, { _, h, m ->
            val names = arrayOf("Domingo", "Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado")
            val checked = BooleanArray(7) { i -> a != null && (a.days and (1 shl i)) != 0 }
            if (a == null) for (i in 1..5) checked[i] = true // novo: seg a sex
            AlertDialog.Builder(this)
                .setTitle("Repetir em quais dias? (nenhum = só uma vez)")
                .setMultiChoiceItems(names, checked) { _, i, on -> checked[i] = on }
                .setPositiveButton("Salvar") { _, _ ->
                    var mask = 0
                    checked.forEachIndexed { i, on -> if (on) mask = mask or (1 shl i) }
                    val time = "%02d:%02d".format(h, m)
                    if (a == null) casa.send("/alarm?add=$time&days=$mask")
                    else casa.send("/alarm?id=${a.id}&time=$time&days=$mask")
                    toast("Despertador das $time salvo no Echo")
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }, h0, m0, true).show()
    }

    /** Digitar o IP do Echo na mão (se a busca automática na rede não achar). */
    /** "Outro" no timer do Echo: digitar os minutos. */
    private fun askTimerMinutes() {
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "minutos"
        }
        AlertDialog.Builder(this)
            .setTitle("Timer no Echo")
            .setMessage("Quantos minutos?")
            .setView(field)
            .setPositiveButton("Iniciar") { _, _ ->
                val min = field.text.toString().toIntOrNull()
                if (min != null && min in 1..1440) casa.send("/timer?start=$min") else toast("Digite de 1 a 1440 minutos")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun askEchoAddress() {
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            hint = "192.168.31.___"
            setText(casa.host.orEmpty())
        }
        AlertDialog.Builder(this)
            .setTitle("Endereço do Echo")
            .setMessage("IP do Echo Show na rede de casa. Deixe em branco para procurar sozinho.")
            .setView(field)
            .setPositiveButton("Salvar") { _, _ ->
                casa.host = field.text.toString()
                lifecycleScope.launch {
                    casa.refresh()
                    toast(if (casa.state.value != null) "Echo encontrado" else "Não respondeu nesse endereço")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun drawerActions() = DrawerActions(
        close = { drawerOpen = false },
        open = { Launch.app(this, it) },
        moveTo = { app, cat ->
            appsRepo.setCategory(app.packageName, cat)
            apps = appsRepo.load()
        },
        details = { SystemActions.appDetails(this, it.packageName) },
        uninstall = { SystemActions.uninstall(this, it.packageName) },
        musicAccess = { grantMediaAccess() },
        bluetoothAccess = {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                toast("O acesso ao Bluetooth já está liberado")
            } else {
                btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
            }
        },
        applyWallpaper = {
            lifecycleScope.launch {
                val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    SystemActions.applyWallpaper(this@MainActivity)
                }
                toast(if (ok) "Papel de parede aplicado" else "Não foi possível aplicar o papel de parede")
            }
        },
        defaultLauncher = { SystemActions.homeSettings(this) },
        echoAddress = { askEchoAddress() },
        lastError = { showLastError() },
    )

    /** Último fechamento com erro: mostra o texto e deixa copiar para mandar. */
    private fun showLastError() {
        val file = java.io.File(filesDir, "ultimo-erro.txt")
        if (!file.exists()) {
            toast("Nenhum erro registrado")
            return
        }
        val text = file.readText()
        val view = android.widget.TextView(this).apply {
            setText(text)
            setTextIsSelectable(true)
            textSize = 11f
            setPadding(48, 24, 48, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("Último erro")
            .setView(android.widget.ScrollView(this).apply { addView(view) })
            .setPositiveButton("Copiar") { _, _ ->
                val cm = getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Erro do launcher", text))
                toast("Erro copiado: cole na conversa com o Claude")
            }
            .setNeutralButton("Apagar") { _, _ -> file.delete(); toast("Registro apagado") }
            .setNegativeButton("Fechar", null)
            .show()
    }

    private fun grantMediaAccess() {
        toast("Ative \"Launcher S24 – música\" na lista")
        SystemActions.notificationAccessSettings(this)
    }

    /** Atalhos do painel Edge: abrem direto a tela certa. Vale pela ação (atalho) ou pelo alias. */
    private fun resolvedAction(intent: Intent?): String? {
        intent?.action?.let { if (it.startsWith("br.joao.launcher.OPEN_")) return it }
        return when (intent?.component?.className) {
            "br.joao.launcher.EsportesAlias" -> OPEN_ESPORTES
            "br.joao.launcher.FinancasAlias" -> OPEN_FINANCAS
            else -> null
        }
    }

    private fun applyShortcutIntent(intent: Intent?) {
        when (resolvedAction(intent)) {
            OPEN_CASA -> { casaInicio = intent?.getStringExtra(EXTRA_CASA_PAGE) ?: "hub"; casaOpen = true; shortcutMode = true }
            OPEN_ESPORTES -> { jogosOpen = true; shortcutMode = true }
            OPEN_FINANCAS -> { finLancar = false; finOpen = true; shortcutMode = true }
            else -> shortcutMode = false
        }
    }

    companion object {
        const val OPEN_CASA = "br.joao.launcher.OPEN_CASA"
        const val EXTRA_CASA_PAGE = "br.joao.launcher.CASA_PAGE"
        const val OPEN_ESPORTES = "br.joao.launcher.OPEN_ESPORTES"
        const val OPEN_FINANCAS = "br.joao.launcher.OPEN_FINANCAS"
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    @Suppress("unused")
    private val transparent = Color.Transparent
}

package br.joao.launcher

import android.Manifest
import android.content.Intent
import android.app.AlertDialog
import android.app.SearchManager
import android.content.pm.PackageManager
import android.media.AudioManager
import android.provider.MediaStore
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
import br.joao.launcher.data.WeatherRepository
import br.joao.launcher.data.WeatherState
import br.joao.launcher.media.MediaMonitor
import br.joao.launcher.ui.CasaActions
import br.joao.launcher.ui.CasaSheet
import br.joao.launcher.ui.DockItem
import br.joao.launcher.ui.MusicPlace
import br.joao.launcher.ui.musicPlace
import br.joao.launcher.ui.DrawerActions
import br.joao.launcher.ui.DrawerScreen
import br.joao.launcher.ui.HomeActions
import br.joao.launcher.ui.HomeScreen
import br.joao.launcher.widget.LockWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime

class MainActivity : ComponentActivity() {

    private lateinit var appsRepo: AppRepository
    private lateinit var batteries: BatteryMonitor
    private lateinit var media: MediaMonitor
    private lateinit var weatherRepo: WeatherRepository
    private lateinit var casa: CasaClient
    private lateinit var audio: AudioManager

    private var drawerOpen by mutableStateOf(false)
    private var casaOpen by mutableStateOf(false)
    private var phoneVolume by mutableStateOf(0)
    private var apps by mutableStateOf<List<AppEntry>>(emptyList())
    private var weather by mutableStateOf<WeatherState?>(null)
    private var mediaAccess by mutableStateOf(false)
    private var dock by mutableStateOf<List<DockItem>>(emptyList())
    private var lastWeather = 0L

    private val btPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        batteries.restart()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        val app = application as LauncherApp
        appsRepo = AppRepository(this)
        batteries = app.batteries
        media = MediaMonitor(this)
        weatherRepo = app.weather
        weather = weatherRepo.cached()
        casa = CasaClient(this)
        audio = getSystemService(AudioManager::class.java)

        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }

        setContent {
            var now by remember { mutableStateOf(LocalDateTime.now()) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = LocalDateTime.now()
                    delay(1000L - (System.currentTimeMillis() % 1000L))
                }
            }
            val battery by batteries.items.collectAsState()
            val playing by media.state.collectAsState()
            val casaState by casa.state.collectAsState()

            BackHandler(enabled = drawerOpen) { drawerOpen = false }
            BackHandler(enabled = casaOpen) { casaOpen = false }

            Box(Modifier.fillMaxSize()) {
                Image(
                    painterResource(R.drawable.wallpaper),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                HomeScreen(
                    now = now,
                    weather = weather,
                    music = playing,
                    hasMediaAccess = mediaAccess,
                    batteries = battery,
                    casa = casaState,
                    dock = dock,
                    actions = homeActions(),
                )
                AnimatedVisibility(
                    visible = drawerOpen,
                    enter = slideInVertically(tween(260)) { it / 3 } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180)),
                ) {
                    DrawerScreen(apps, drawerActions())
                }
                // Cartão Casa (Echo Show): sobe de baixo ao tocar no widget
                AnimatedVisibility(
                    visible = casaOpen,
                    enter = slideInVertically(tween(260)) { it / 3 } + fadeIn(tween(200)),
                    exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180)),
                ) {
                    CasaSheet(casaState, playing, phoneVolume, casaActions())
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        apps = appsRepo.load()
        dock = dockItems()
        batteries.start()
        mediaAccess = media.hasAccess()
        media.start()
        refreshWeather()
        casa.start()
    }

    override fun onPause() {
        super.onPause()
        drawerOpen = false
        casaOpen = false
        casa.stop()
    }

    override fun onDestroy() {
        media.stop()
        super.onDestroy()
    }

    /** Botão "home" com o launcher já aberto: fecha a gaveta. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        drawerOpen = false
        casaOpen = false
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

    private fun dockItems(): List<DockItem> {
        val candidates = listOf(
            Triple("Telefone", "phone", listOf("com.samsung.android.dialer", "com.google.android.dialer")),
            Triple("WhatsApp", "chat", listOf("com.whatsapp", "com.whatsapp.w4b")),
            Triple("Instagram", "camsq", listOf("com.instagram.android")),
            Triple("X", "x", listOf("com.twitter.android")),
            Triple("Câmera", "camera", listOf("com.sec.android.app.camera", "com.google.android.GoogleCamera")),
        )
        return candidates.mapNotNull { (label, glyph, pkgs) ->
            val pkg = pkgs.firstOrNull { Launch.isInstalled(this, it) } ?: return@mapNotNull null
            DockItem(label, glyph) { Launch.pkg(this, pkg) }
        }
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
        lens = { SystemActions.lens(this) },
        openDrawer = { drawerOpen = true },
        notifications = { SystemActions.expandNotifications(this) },
        openWeather = { Launch.pkg(this, "com.sec.android.daemonapp", "com.google.android.googlequicksearchbox") },
        openCasa = {
            phoneVolume = currentPhoneVolume()
            casaOpen = true
            lifecycleScope.launch { casa.refresh() }
        },
    )

    // ------------------------------------------------------------------ Modo Casa (Echo Show)

    private fun currentPhoneVolume(): Int {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
    }

    private fun place(): MusicPlace = musicPlace(casa.state.value, media.state.value)

    private fun casaActions() = CasaActions(
        close = { casaOpen = false },
        acPower = { casa.send("/ac?power=toggle") },
        acMinus = { casa.send("/ac?delta=-1") },
        acPlus = { casa.send("/ac?delta=1") },
        acMode = { casa.send("/ac?mode=next") },
        acSleep = { casa.send("/ac?sleep=toggle") },
        acTurbo = { casa.send("/ac?turbo=toggle") },
        musicPrev = { if (place() == MusicPlace.ECHO) casa.send("/music?cmd=prev") else media.previous() },
        musicNext = { if (place() == MusicPlace.ECHO) casa.send("/music?cmd=next") else media.next() },
        musicToggle = {
            when {
                place() == MusicPlace.ECHO -> casa.send("/music?cmd=toggle")
                media.state.value != null -> media.playPause()
                else -> homeActions().openMusic()
            }
        },
        playOnEcho = { moveMusicToEcho() },
        playOnPhone = { moveMusicToPhone() },
        volume = { pct ->
            if (place() == MusicPlace.ECHO) {
                casa.send("/music?vol=$pct")
            } else {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (pct * max + 50) / 100, 0)
                phoneVolume = currentPhoneVolume()
            }
        },
        openMusicApp = { casaOpen = false; homeActions().openMusic() },
        sceneSleep = { casa.send("/scene?name=sleep"); toast("Echo em modo Dormir") },
        sceneOff = { casa.send("/scene?name=off"); toast("Ar desligado e música do Echo pausada") },
    )

    /** Celular -> Echo: pausa aqui e pede ao Echo para tocar a mesma música. */
    private fun moveMusicToEcho() {
        val now = media.state.value
        if (now?.playing == true) media.playPause()
        if (now != null && now.title.isNotBlank()) {
            casa.send("/music?play_query=${casa.encode(now.title)}&artist=${casa.encode(now.artist)}")
        } else {
            casa.send("/music?cmd=play")
        }
    }

    /** Echo -> celular: pausa o Echo e abre a mesma música no YouTube Music daqui. */
    private fun moveMusicToPhone() {
        val echo = casa.state.value ?: return
        casa.send("/music?cmd=pause")
        val query = listOf(echo.musicTitle, echo.musicArtist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) {
            homeActions().openMusic()
            return
        }
        val ytMusic = "com.google.android.apps.youtube.music"
        val search = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            if (Launch.isInstalled(this@MainActivity, ytMusic)) setPackage(ytMusic)
        }
        if (!Launch.intent(this, search)) homeActions().openMusic()
    }

    /** Digitar o IP do Echo na mão (se a busca automática na rede não achar). */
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
    )

    private fun grantMediaAccess() {
        toast("Ative \"Launcher S24 – música\" na lista")
        SystemActions.notificationAccessSettings(this)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    @Suppress("unused")
    private val transparent = Color.Transparent
}

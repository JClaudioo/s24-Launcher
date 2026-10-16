package br.joao.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import br.joao.launcher.data.Launch
import br.joao.launcher.data.SystemActions
import br.joao.launcher.data.WeatherRepository
import br.joao.launcher.data.WeatherState
import br.joao.launcher.media.MediaMonitor
import br.joao.launcher.ui.DockItem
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

    private var drawerOpen by mutableStateOf(false)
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

            BackHandler(enabled = drawerOpen) { drawerOpen = false }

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
    }

    override fun onPause() {
        super.onPause()
        drawerOpen = false
    }

    override fun onDestroy() {
        media.stop()
        super.onDestroy()
    }

    /** Botão "home" com o launcher já aberto: fecha a gaveta. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        drawerOpen = false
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
    )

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
    )

    private fun grantMediaAccess() {
        toast("Ative \"Launcher S24 – música\" na lista")
        SystemActions.notificationAccessSettings(this)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    @Suppress("unused")
    private val transparent = Color.Transparent
}

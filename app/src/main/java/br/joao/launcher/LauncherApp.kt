package br.joao.launcher

import android.app.Application
import br.joao.launcher.data.BatteryMonitor
import br.joao.launcher.data.WeatherRepository
import br.joao.launcher.widget.LockWidget
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * Mantém o monitor de baterias vivo enquanto o processo do launcher existir,
 * para o widget da tela de bloqueio se atualizar mesmo com o launcher em segundo plano.
 */
class LauncherApp : Application() {
    lateinit var batteries: BatteryMonitor
        private set
    lateinit var weather: WeatherRepository
        private set

    private val scope = MainScope()

    override fun onCreate() {
        super.onCreate()
        batteries = BatteryMonitor(this)
        weather = WeatherRepository(this)
        batteries.start()
        scope.launch {
            batteries.items.collect { LockWidget.updateAll(this@LauncherApp) }
        }
    }
}

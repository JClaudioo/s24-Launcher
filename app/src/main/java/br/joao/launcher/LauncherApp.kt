package br.joao.launcher

import android.app.Application
import br.joao.launcher.data.BatteryMonitor
import br.joao.launcher.data.WeatherRepository
import br.joao.launcher.widget.BatteryWidget
import br.joao.launcher.widget.LockWidget
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * Mantém o monitor de baterias vivo enquanto o processo do launcher existir,
 * para o widget da tela de bloqueio se atualizar mesmo com o launcher em segundo plano.
 */
class LauncherApp : Application() {
    /**
     * Se o launcher fechar com erro, guarda o motivo em "ultimo-erro.txt" antes de fechar.
     * Dá para ver e copiar em Gaveta › Mais opções › Último erro.
     */
    private fun guardarErros() {
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, erro ->
            runCatching {
                val versao = packageManager.getPackageInfo(packageName, 0).versionName
                val quando = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date())
                java.io.File(filesDir, "ultimo-erro.txt").writeText(
                    "Launcher S24 $versao · $quando\n\n" + android.util.Log.getStackTraceString(erro),
                )
            }
            anterior?.uncaughtException(thread, erro)
        }
    }

    lateinit var batteries: BatteryMonitor
        private set
    lateinit var weather: WeatherRepository
        private set

    /** Próximo jogo, tabela, resumo de ontem e detalhes do jogo. */
    val extras = br.joao.launcher.data.ExtrasRepository()

    /** Jogos seguidos (sininho): a tela Jogos e a ilha usam o mesmo. */
    lateinit var seguidos: br.joao.launcher.data.Seguidos
        private set

    /** Jogos do dia: fica no app (e não na tela) para não perder o que já carregou. */
    lateinit var jogos: br.joao.launcher.data.JogosRepository
        private set

    private val scope = MainScope()

    override fun onCreate() {
        super.onCreate()
        guardarErros()
        batteries = BatteryMonitor(this)
        weather = WeatherRepository(this)
        seguidos = br.joao.launcher.data.Seguidos(this)
        jogos = br.joao.launcher.data.JogosRepository {
            val cm = getSystemService(android.net.ConnectivityManager::class.java)
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }
        batteries.start()
        scope.launch {
            batteries.items.collect {
                LockWidget.updateAll(this@LauncherApp)
                BatteryWidget.updateAll(this@LauncherApp)
            }
        }
    }
}

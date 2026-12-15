package br.joao.launcher.widget

import android.appwidget.AppWidgetHost
import android.content.Context

/** Id fixo do host de widgets deste launcher (precisa ser único dentro do pacote). */
const val WIDGET_HOST_ID = 0x5241 // "RA" de Relógio/Arte — qualquer valor estável serve

/** Host de widgets do launcher: permite embutir widgets de outros apps na tela inicial. */
class LauncherWidgetHost(context: Context) : AppWidgetHost(context, WIDGET_HOST_ID)

/**
 * Preferências dos widgets e do dock.
 * - home_widget_id: id do widget fixado na "zona de widget" (Fase 1: um só).
 * - dock: pacotes dos apps do dock, um por linha; vazio = slot "Escolher".
 */
object WidgetPrefs {
    private const val FILE = "launcher_widgets"
    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun widgetId(c: Context): Int = sp(c).getInt("home_widget_id", -1)
    fun setWidgetId(c: Context, id: Int) = sp(c).edit().putInt("home_widget_id", id).apply()
    fun clearWidget(c: Context) = sp(c).edit().remove("home_widget_id").apply()

    /** Pacotes do dock salvos pelo usuário; lista vazia = ainda usa o padrão. */
    fun dock(c: Context): List<String> {
        val s = sp(c).getString("dock", "") ?: ""
        return if (s.isBlank()) emptyList() else s.split("\n")
    }
    fun setDock(c: Context, pkgs: List<String>) = sp(c).edit().putString("dock", pkgs.joinToString("\n")).apply()
}

package br.joao.launcher.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews
import br.joao.launcher.R

/**
 * Widget de baterias para a tela inicial (celular sempre; relógio e fones só quando conectados).
 * Reaproveita o desenho do LockWidget, sem a pílula do clima.
 */
class BatteryWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { runCatching { render(context, manager, it) } }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        render(context, manager, id)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, BatteryWidget::class.java))
                .forEach { runCatching { render(context, manager, it) } }
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val items = LockWidget.currentItems(context)
            val bmp = LockWidget.batteryBitmap(context, items)
            val views = RemoteViews(context.packageName, R.layout.widget_lock)
            views.setImageViewBitmap(R.id.widget_image, bmp)
            manager.updateAppWidget(id, views)
        }
    }
}

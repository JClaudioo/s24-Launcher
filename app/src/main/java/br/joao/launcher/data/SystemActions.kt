package br.joao.launcher.data

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import br.joao.launcher.R

object SystemActions {
    private const val GOOGLE = "com.google.android.googlequicksearchbox"

    @SuppressLint("WrongConstant")
    fun expandNotifications(context: Context) {
        runCatching {
            val service = context.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager")
                .getMethod("expandNotificationsPanel")
                .invoke(service)
        }
    }

    fun search(context: Context) {
        Launch.intent(context, Intent("android.search.action.GLOBAL_SEARCH").setPackage(GOOGLE)) ||
            Launch.intent(context, Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", "")) ||
            Launch.pkg(context, GOOGLE)
    }

    fun voiceSearch(context: Context) {
        Launch.intent(context, Intent(RecognizerIntent.ACTION_WEB_SEARCH).setPackage(GOOGLE)) ||
            Launch.intent(context, Intent(Intent.ACTION_VOICE_COMMAND)) ||
            Launch.pkg(context, GOOGLE)
    }

    fun lens(context: Context) {
        Launch.intent(context, Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://lens")).setPackage(GOOGLE)) ||
            Launch.pkg(context, "com.google.ar.lens", GOOGLE)
    }

    fun notificationAccessSettings(context: Context) {
        Launch.intent(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun appDetails(context: Context, pkg: String) {
        Launch.intent(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    }

    fun uninstall(context: Context, pkg: String) {
        Launch.intent(context, Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
    }

    fun homeSettings(context: Context) {
        Launch.intent(context, Intent(Settings.ACTION_HOME_SETTINGS))
    }

    /** Aplica o papel de parede da árvore no sistema (tela inicial e de bloqueio). */
    fun applyWallpaper(context: Context): Boolean = runCatching {
        val bmp = BitmapFactory.decodeResource(context.resources, R.drawable.wallpaper)
        WallpaperManager.getInstance(context).setBitmap(
            bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK,
        )
        true
    }.getOrDefault(false)
}

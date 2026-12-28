package br.joao.launcher.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import br.joao.launcher.R
import br.joao.launcher.media.MediaListenerService

/**
 * Widget 4x1 de "Tocando agora" para a tela inicial.
 * Mostra a música da sessão de mídia ativa (Spotify e outros) com capa,
 * título/artista e controles (anterior / play-pausa / próxima). Tocar na
 * capa/texto abre o app de música. Precisa do acesso a notificações (o mesmo
 * do mini player do painel) para ler a sessão de mídia.
 */
class MediaWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { runCatching { render(context, manager, it) } }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        render(context, manager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PREV -> controller(context)?.transportControls?.skipToPrevious()
            ACTION_NEXT -> controller(context)?.transportControls?.skipToNext()
            ACTION_TOGGLE -> controller(context)?.let { c ->
                if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
                else c.transportControls.play()
            }
        }
        if (intent.action == ACTION_PREV || intent.action == ACTION_NEXT || intent.action == ACTION_TOGGLE) {
            updateAll(context)
        }
    }

    companion object {
        private const val ACTION_PREV = "br.joao.launcher.media.PREV"
        private const val ACTION_NEXT = "br.joao.launcher.media.NEXT"
        private const val ACTION_TOGGLE = "br.joao.launcher.media.TOGGLE"
        private const val SPOTIFY = "com.spotify.music"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, MediaWidget::class.java))
                .forEach { runCatching { render(context, manager, it) } }
        }

        /** Sessão de mídia ativa (a que está tocando; senão a primeira com metadados). */
        private fun controller(context: Context): MediaController? {
            val msm = context.getSystemService(MediaSessionManager::class.java) ?: return null
            val comp = ComponentName(context, MediaListenerService::class.java)
            val list = runCatching { msm.getActiveSessions(comp) }.getOrDefault(emptyList())
            return list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: list.firstOrNull { it.metadata != null }
        }

        private fun broadcast(context: Context, action: String): PendingIntent {
            val i = Intent(context, MediaWidget::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context, action.hashCode(), i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val v = RemoteViews(context.packageName, R.layout.widget_media)
            val c = controller(context)
            val md = c?.metadata
            val playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING

            if (md != null) {
                val title = md.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: "—"
                val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
                v.setTextViewText(R.id.media_title, title)
                v.setTextViewText(R.id.media_artist, artist)
                v.setViewVisibility(R.id.media_artist, if (artist.isBlank()) View.GONE else View.VISIBLE)

                val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                if (art != null) {
                    v.setViewVisibility(R.id.media_art, View.VISIBLE)
                    v.setImageViewBitmap(R.id.media_art, rounded(art))
                } else {
                    v.setViewVisibility(R.id.media_art, View.GONE)
                }
            } else {
                v.setTextViewText(R.id.media_title, "Nada tocando")
                v.setTextViewText(R.id.media_artist, "")
                v.setViewVisibility(R.id.media_artist, View.GONE)
                v.setViewVisibility(R.id.media_art, View.GONE)
            }

            v.setImageViewResource(R.id.media_toggle, if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            v.setOnClickPendingIntent(R.id.media_prev, broadcast(context, ACTION_PREV))
            v.setOnClickPendingIntent(R.id.media_toggle, broadcast(context, ACTION_TOGGLE))
            v.setOnClickPendingIntent(R.id.media_next, broadcast(context, ACTION_NEXT))

            val pkg = c?.packageName ?: SPOTIFY
            context.packageManager.getLaunchIntentForPackage(pkg)?.let { li ->
                v.setOnClickPendingIntent(
                    R.id.media_main,
                    PendingIntent.getActivity(
                        context, pkg.hashCode(), li,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }

            manager.updateAppWidget(id, v)
        }

        /** Recorta a capa em quadrado e arredonda as bordas (para combinar com o visual). */
        private fun rounded(src: Bitmap): Bitmap {
            val size = 120
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
            val r = size * 0.2f
            canvas.drawRoundRect(rect, r, r, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            val s = minOf(src.width, src.height)
            val sx = (src.width - s) / 2
            val sy = (src.height - s) / 2
            canvas.drawBitmap(src, Rect(sx, sy, sx + s, sy + s), rect, paint)
            return out
        }
    }
}

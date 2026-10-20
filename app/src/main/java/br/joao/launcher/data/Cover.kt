package br.joao.launcher.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Capa da música que toca no Echo, pela imagem do YouTube (i.ytimg.com) do código da música.
 * A imagem "hqdefault" vem com faixas pretas; corta o quadrado do meio, que é a capa do álbum.
 * Guarda as últimas capas para não baixar de novo.
 */
object Cover {
    private val cache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > 12
    }

    suspend fun load(id: String): Bitmap? {
        if (!Regex("[A-Za-z0-9_-]{11}").matches(id)) return null
        synchronized(cache) { cache[id] }?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL("https://i.ytimg.com/vi/$id/hqdefault.jpg").openConnection() as HttpURLConnection
                conn.connectTimeout = 4000
                conn.readTimeout = 6000
                val raw = try { BitmapFactory.decodeStream(conn.inputStream) } finally { conn.disconnect() }
                raw?.let { square(it) }
            }.getOrNull()?.also { bmp -> synchronized(cache) { cache[id] = bmp } }
        }
    }

    /** 480×360 com faixas: o conteúdo 16:9 fica entre as faixas, e a capa é o quadrado do meio. */
    private fun square(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val contentH = if (w * 3 == h * 4) w * 9 / 16 else h // 4:3 com faixas → altura útil 16:9
        val side = minOf(w, contentH)
        val x = (w - side) / 2
        val y = (h - side) / 2
        return Bitmap.createBitmap(b, x, y, side, side)
    }
}

package br.joao.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Process
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

enum class Category(val label: String, val glyph: String) {
    CONVERSAS("Conversas", "chat"),
    SOCIAL("Social", "users"),
    MIDIA("Mídia", "playc"),
    TRABALHO("Trabalho", "briefcase"),
    FERRAMENTAS("Ferramentas", "wrench"),
    AJUSTES("Ajustes", "gear"),
}

data class AppEntry(
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val category: Category,
    /** Nome do ícone desenhado à mão, se existir para este app. */
    val glyph: String?,
    /** Camada monocromática do ícone do próprio app (ícones temáticos), já pintada de branco. */
    val mono: ImageBitmap?,
)

object KnownApps {
    /** Pacote -> ícone desenhado. */
    val glyphs: Map<String, String> = mapOf(
        "com.whatsapp" to "chat",
        "com.whatsapp.w4b" to "chat",
        "com.samsung.android.dialer" to "phone",
        "com.google.android.dialer" to "phone",
        "com.samsung.android.messaging" to "message",
        "com.google.android.apps.messaging" to "message",
        "com.google.android.gm" to "mail",
        "com.microsoft.office.outlook" to "mail",
        "org.telegram.messenger" to "send",
        "com.samsung.android.app.contacts" to "users",
        "com.google.android.contacts" to "users",
        "com.instagram.android" to "camsq",
        "com.twitter.android" to "x",
        "com.facebook.katana" to "users",
        "com.zhiliaoapp.musically" to "music",
        "com.ss.android.ugc.trill" to "music",
        "com.linkedin.android" to "briefcase",
        "com.google.android.apps.youtube.music" to "music",
        "com.spotify.music" to "music",
        "com.google.android.youtube" to "video",
        "com.sec.android.gallery3d" to "image",
        "com.google.android.apps.photos" to "image",
        "com.sec.android.app.camera" to "camera",
        "com.netflix.mediaclient" to "film",
        "com.sec.android.app.voicenote" to "mic",
        "com.microsoft.office.excel" to "sheet",
        "com.google.android.apps.docs.editors.sheets" to "sheet",
        "com.google.android.apps.docs" to "drive",
        "com.samsung.android.calendar" to "calendar",
        "com.google.android.calendar" to "calendar",
        "com.samsung.android.app.notes" to "note",
        "com.google.android.keep" to "note",
        "com.anthropic.claude" to "spark",
        "com.android.chrome" to "globe",
        "com.sec.android.app.sbrowser" to "globe",
        "com.google.android.apps.maps" to "map",
        "com.waze" to "map",
        "com.sec.android.app.clockpackage" to "clock",
        "com.google.android.deskclock" to "clock",
        "com.sec.android.app.popupcalculator" to "calc",
        "com.google.android.calculator" to "calc",
        "com.sec.android.app.myfiles" to "folder",
        "com.google.android.apps.nbu.files" to "folder",
        "com.sec.android.daemonapp" to "sun",
        "com.android.settings" to "gear",
        "com.android.vending" to "store",
        "com.sec.android.app.samsungapps" to "bag",
        "com.nu.production" to "bank",
        "br.com.bb.android" to "bank",
        "com.itau" to "bank",
        "br.com.bradesco" to "bank",
        "com.picpay" to "bank",
        "br.com.intermedium" to "bank",
        "com.mercadopago.wallet" to "bank",
    )

    /** Pacote -> categoria padrão (antes de qualquer escolha do usuário). */
    val categories: Map<String, Category> = mapOf(
        "com.whatsapp" to Category.CONVERSAS,
        "com.whatsapp.w4b" to Category.CONVERSAS,
        "com.samsung.android.dialer" to Category.CONVERSAS,
        "com.google.android.dialer" to Category.CONVERSAS,
        "com.samsung.android.messaging" to Category.CONVERSAS,
        "com.google.android.apps.messaging" to Category.CONVERSAS,
        "com.google.android.gm" to Category.CONVERSAS,
        "com.microsoft.office.outlook" to Category.CONVERSAS,
        "org.telegram.messenger" to Category.CONVERSAS,
        "com.samsung.android.app.contacts" to Category.CONVERSAS,
        "com.google.android.contacts" to Category.CONVERSAS,
        "com.instagram.android" to Category.SOCIAL,
        "com.twitter.android" to Category.SOCIAL,
        "com.facebook.katana" to Category.SOCIAL,
        "com.zhiliaoapp.musically" to Category.SOCIAL,
        "com.ss.android.ugc.trill" to Category.SOCIAL,
        "com.linkedin.android" to Category.SOCIAL,
        "com.google.android.apps.youtube.music" to Category.MIDIA,
        "com.spotify.music" to Category.MIDIA,
        "com.google.android.youtube" to Category.MIDIA,
        "com.sec.android.gallery3d" to Category.MIDIA,
        "com.google.android.apps.photos" to Category.MIDIA,
        "com.sec.android.app.camera" to Category.MIDIA,
        "com.netflix.mediaclient" to Category.MIDIA,
        "com.sec.android.app.voicenote" to Category.MIDIA,
        "com.microsoft.office.excel" to Category.TRABALHO,
        "com.google.android.apps.docs.editors.sheets" to Category.TRABALHO,
        "com.google.android.apps.docs" to Category.TRABALHO,
        "com.samsung.android.calendar" to Category.TRABALHO,
        "com.google.android.calendar" to Category.TRABALHO,
        "com.samsung.android.app.notes" to Category.TRABALHO,
        "com.google.android.keep" to Category.TRABALHO,
        "com.anthropic.claude" to Category.TRABALHO,
        "com.nu.production" to Category.TRABALHO,
        "br.com.bb.android" to Category.TRABALHO,
        "com.itau" to Category.TRABALHO,
        "br.com.bradesco" to Category.TRABALHO,
        "com.android.chrome" to Category.FERRAMENTAS,
        "com.google.android.apps.maps" to Category.FERRAMENTAS,
        "com.sec.android.app.clockpackage" to Category.FERRAMENTAS,
        "com.sec.android.app.popupcalculator" to Category.FERRAMENTAS,
        "com.sec.android.app.myfiles" to Category.FERRAMENTAS,
        "com.sec.android.daemonapp" to Category.FERRAMENTAS,
        "com.android.settings" to Category.AJUSTES,
        "com.android.vending" to Category.AJUSTES,
        "com.sec.android.app.samsungapps" to Category.AJUSTES,
    )
}

class AppRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("categorias", Context.MODE_PRIVATE)
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val monoCache = HashMap<String, ImageBitmap?>()

    fun load(): List<AppEntry> {
        val list = launcherApps.getActivityList(null, Process.myUserHandle())
        return list
            .filter { it.applicationInfo.packageName != context.packageName }
            .map { info ->
                val pkg = info.applicationInfo.packageName
                val glyph = KnownApps.glyphs[pkg]
                AppEntry(
                    label = info.label?.toString() ?: pkg,
                    packageName = pkg,
                    component = info.componentName,
                    category = categoryFor(pkg, info.applicationInfo),
                    glyph = glyph,
                    mono = if (glyph == null) monoFor(info.componentName.flattenToString()) {
                        info.getIcon(0)
                    } else null,
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    fun setCategory(pkg: String, category: Category) {
        prefs.edit().putString(pkg, category.name).apply()
    }

    private fun categoryFor(pkg: String, ai: ApplicationInfo): Category {
        prefs.getString(pkg, null)?.let { saved ->
            runCatching { return Category.valueOf(saved) }
        }
        KnownApps.categories[pkg]?.let { return it }
        return when (ai.category) {
            ApplicationInfo.CATEGORY_SOCIAL -> Category.SOCIAL
            ApplicationInfo.CATEGORY_AUDIO,
            ApplicationInfo.CATEGORY_VIDEO,
            ApplicationInfo.CATEGORY_IMAGE,
            ApplicationInfo.CATEGORY_GAME,
            ApplicationInfo.CATEGORY_NEWS -> Category.MIDIA
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> Category.TRABALHO
            else -> if (pkg.startsWith("com.samsung.android.app.settings") || pkg.contains("settings")) {
                Category.AJUSTES
            } else {
                Category.FERRAMENTAS
            }
        }
    }

    /** Pega a camada monocromática (ícones temáticos do Android 13+) e pinta de branco. */
    private fun monoFor(key: String, icon: () -> android.graphics.drawable.Drawable?): ImageBitmap? =
        monoCache.getOrPut(key) {
            runCatching {
                val d = icon() as? AdaptiveIconDrawable ?: return@runCatching null
                val mono = d.monochrome?.mutate() ?: return@runCatching null
                val size = 144
                val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                // A camada tem 108dp com a área útil nos 72dp centrais: amplia para preencher.
                val extra = size / 4
                mono.setBounds(-extra, -extra, size + extra, size + extra)
                mono.setTint(android.graphics.Color.WHITE)
                mono.draw(canvas)
                bmp.asImageBitmap()
            }.getOrNull()
        }
}

object Launch {
    fun app(context: Context, entry: AppEntry) {
        runCatching {
            context.getSystemService(LauncherApps::class.java)
                .startMainActivity(entry.component, Process.myUserHandle(), null, null)
        }.onFailure { pkg(context, entry.packageName) }
    }

    fun pkg(context: Context, vararg packages: String): Boolean {
        for (p in packages) {
            val intent = context.packageManager.getLaunchIntentForPackage(p) ?: continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return false
    }

    fun intent(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    fun isInstalled(context: Context, pkg: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(pkg) != null
}

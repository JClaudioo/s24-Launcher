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
    DINHEIRO("Dinheiro", "bank"),
    COMPRAS("Compras e viagens", "cart"),
    CASA("Casa e saúde", "home"),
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
    /** Silhueta do ícone do próprio app (camada monocromática ou a frente do ícone), já pintada de escuro. */
    val mono: ImageBitmap?,
)

object KnownApps {
    /** Pacote -> ícone desenhado (modelo 4: todos os apps do João têm desenho próprio). */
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
        "com.discord" to "headset",
        "com.instagram.android" to "camsq",
        "com.twitter.android" to "x",
        "com.facebook.katana" to "users",
        "com.zhiliaoapp.musically" to "music",
        "com.ss.android.ugc.trill" to "music",
        "com.linkedin.android" to "briefcase",
        "com.reddit.frontpage" to "chat",
        "com.letterboxd.letterboxd" to "film",
        "com.snowcorp.stickerly.android" to "sticker",
        "com.tippingcanoe.pelando" to "flame",
        "com.google.android.apps.youtube.music" to "music",
        "com.spotify.music" to "music",
        "com.google.android.youtube" to "video",
        "com.sec.android.gallery3d" to "image",
        "com.google.android.apps.photos" to "photos",
        "com.sec.android.app.camera" to "camera",
        "com.netflix.mediaclient" to "film",
        "com.sec.android.app.voicenote" to "mic",
        "com.globo.globotv" to "tv",
        "com.disney.disneyplus" to "estrela",
        "com.wbd.stream" to "tela",
        "com.stremio.one" to "playc",
        "com.mm.droid.livetv.tvmais" to "antenna",
        "io.stashteam.games.tracker.stashapp" to "game",
        "com.google.android.apps.books" to "note",
        "com.samsung.android.app.galaxyraw" to "camera",
        "com.microsoft.office.excel" to "sheet",
        "com.google.android.apps.docs.editors.sheets" to "sheet",
        "com.google.android.apps.docs" to "drive",
        "com.samsung.android.calendar" to "calendar",
        "com.google.android.calendar" to "calendar",
        "com.samsung.android.app.notes" to "note",
        "com.google.android.keep" to "note",
        "com.anthropic.claude" to "spark",
        "com.samsung.android.app.reminder" to "bell",
        "br.jus.tse.eleitoral.etitulo" to "ballot",
        "br.gov.meugovbr" to "doc",
        "br.gov.serpro.cnhe" to "idcard",
        "br.gov.dataprev.carteiradigital" to "idcard",
        "br.com.correios.preatendimento" to "parcel",
        "com.joao.financas" to "chart",
        "com.itau" to "bank",
        "br.com.intermedium" to "card",
        "br.gov.caixa.tem" to "piggy",
        "com.mercadopago.wallet" to "wallet",
        "br.com.xp.carteira" to "trend",
        "br.gov.caixa.fgts.trabalhador" to "coin",
        "com.samsung.android.spay" to "cards",
        "com.nu.production" to "card",
        "br.com.bb.android" to "bank",
        "br.com.bradesco" to "bank",
        "com.picpay" to "wallet",
        "br.gov.caixa.loterias.apostas" to "ticket",
        "br.com.livelo.app" to "star",
        "com.amazon.mShop.android.shopping" to "parcel",
        "com.alibaba.aliexpresshd" to "bag",
        "com.zzkko" to "hanger",
        "com.shopee.br" to "tag",
        "com.mercadolibre" to "cart",
        "com.airbnb.android" to "home",
        "br.com.voeazul" to "plane",
        "br.com.passagensimperdiveis" to "ticket",
        "com.tripadvisor.tripadvisor" to "compass",
        "com.waze" to "route",
        "com.google.android.apps.maps" to "map",
        "com.ubercab" to "car",
        "com.samsung.shop" to "bag",
        "com.samsung.android.oneconnect" to "hub",
        "com.tuya.smartlife" to "bulb",
        "com.xiaomi.smarthome" to "plug",
        "br.com.badbit.gigabytetelecom" to "wifi",
        "com.aiswei.international" to "solar",
        "com.sec.android.app.shealth" to "heart",
        "com.huami.watch.hmwatchmanager" to "watch",
        "com.hasz.gymrats.app" to "dumbbell",
        "br.com.fitastic.appaluno" to "pulse",
        "com.vgfit.timerplus" to "timer",
        "com.strava" to "pulse",
        "com.samsung.android.app.watchmanager" to "watch",
        "com.amazon.dee.app" to "speaker",
        "com.android.chrome" to "globe",
        "com.sec.android.app.sbrowser" to "globe",
        "com.brave.browser" to "globe",
        "com.google.android.googlequicksearchbox" to "search",
        "com.x8bit.bitwarden" to "shield",
        "com.sec.android.app.clockpackage" to "clock",
        "com.google.android.deskclock" to "clock",
        "com.sec.android.app.popupcalculator" to "calc",
        "com.google.android.calculator" to "calc",
        "com.sec.android.app.myfiles" to "folder",
        "com.google.android.apps.nbu.files" to "folder",
        "com.sec.android.daemonapp" to "sun",
        "com.samsung.android.app.find" to "target",
        "com.google.android.projection.gearhead" to "car",
        "com.examobile.bubblelevel" to "sliders",
        "com.android.settings" to "gear",
        "com.android.vending" to "store",
        "com.sec.android.app.samsungapps" to "galaxystore",
        "com.samsung.android.goodlock" to "lock",
        "com.samsung.android.qstuner" to "sliders",
        "com.samsung.systemui.navillera" to "navbar",
        "com.samsung.systemui.notilus" to "notif",
        "com.samsung.android.themedesigner" to "palette",
        "com.samsung.android.app.cameraassistant" to "aperture",
        "com.samsung.android.app.homestar" to "home",
        "com.samsung.systemui.lockstar" to "lock",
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
        "com.discord" to Category.CONVERSAS,
        "com.instagram.android" to Category.SOCIAL,
        "com.twitter.android" to Category.SOCIAL,
        "com.facebook.katana" to Category.SOCIAL,
        "com.zhiliaoapp.musically" to Category.SOCIAL,
        "com.ss.android.ugc.trill" to Category.SOCIAL,
        "com.linkedin.android" to Category.SOCIAL,
        "com.reddit.frontpage" to Category.SOCIAL,
        "com.letterboxd.letterboxd" to Category.SOCIAL,
        "com.snowcorp.stickerly.android" to Category.SOCIAL,
        "com.tippingcanoe.pelando" to Category.SOCIAL,
        "com.google.android.apps.youtube.music" to Category.MIDIA,
        "com.spotify.music" to Category.MIDIA,
        "com.google.android.youtube" to Category.MIDIA,
        "com.sec.android.gallery3d" to Category.MIDIA,
        "com.google.android.apps.photos" to Category.MIDIA,
        "com.sec.android.app.camera" to Category.MIDIA,
        "com.netflix.mediaclient" to Category.MIDIA,
        "com.sec.android.app.voicenote" to Category.MIDIA,
        "com.globo.globotv" to Category.MIDIA,
        "com.disney.disneyplus" to Category.MIDIA,
        "com.wbd.stream" to Category.MIDIA,
        "com.stremio.one" to Category.MIDIA,
        "com.mm.droid.livetv.tvmais" to Category.MIDIA,
        "io.stashteam.games.tracker.stashapp" to Category.MIDIA,
        "com.google.android.apps.books" to Category.MIDIA,
        "com.samsung.android.app.galaxyraw" to Category.MIDIA,
        "com.microsoft.office.excel" to Category.TRABALHO,
        "com.google.android.apps.docs.editors.sheets" to Category.TRABALHO,
        "com.google.android.apps.docs" to Category.TRABALHO,
        "com.samsung.android.calendar" to Category.TRABALHO,
        "com.google.android.calendar" to Category.TRABALHO,
        "com.samsung.android.app.notes" to Category.TRABALHO,
        "com.google.android.keep" to Category.TRABALHO,
        "com.anthropic.claude" to Category.TRABALHO,
        "com.samsung.android.app.reminder" to Category.TRABALHO,
        "br.jus.tse.eleitoral.etitulo" to Category.TRABALHO,
        "br.gov.meugovbr" to Category.TRABALHO,
        "br.gov.serpro.cnhe" to Category.TRABALHO,
        "br.gov.dataprev.carteiradigital" to Category.TRABALHO,
        "br.com.correios.preatendimento" to Category.TRABALHO,
        "com.joao.financas" to Category.DINHEIRO,
        "com.itau" to Category.DINHEIRO,
        "br.com.intermedium" to Category.DINHEIRO,
        "br.gov.caixa.tem" to Category.DINHEIRO,
        "com.mercadopago.wallet" to Category.DINHEIRO,
        "br.com.xp.carteira" to Category.DINHEIRO,
        "br.gov.caixa.fgts.trabalhador" to Category.DINHEIRO,
        "com.samsung.android.spay" to Category.DINHEIRO,
        "com.nu.production" to Category.DINHEIRO,
        "br.com.bb.android" to Category.DINHEIRO,
        "br.com.bradesco" to Category.DINHEIRO,
        "com.picpay" to Category.DINHEIRO,
        "br.gov.caixa.loterias.apostas" to Category.DINHEIRO,
        "br.com.livelo.app" to Category.DINHEIRO,
        "com.amazon.mShop.android.shopping" to Category.COMPRAS,
        "com.alibaba.aliexpresshd" to Category.COMPRAS,
        "com.zzkko" to Category.COMPRAS,
        "com.shopee.br" to Category.COMPRAS,
        "com.mercadolibre" to Category.COMPRAS,
        "com.airbnb.android" to Category.COMPRAS,
        "br.com.voeazul" to Category.COMPRAS,
        "br.com.passagensimperdiveis" to Category.COMPRAS,
        "com.tripadvisor.tripadvisor" to Category.COMPRAS,
        "com.waze" to Category.COMPRAS,
        "com.google.android.apps.maps" to Category.COMPRAS,
        "com.ubercab" to Category.COMPRAS,
        "com.samsung.shop" to Category.COMPRAS,
        "com.samsung.android.oneconnect" to Category.CASA,
        "com.tuya.smartlife" to Category.CASA,
        "com.xiaomi.smarthome" to Category.CASA,
        "br.com.badbit.gigabytetelecom" to Category.CASA,
        "com.aiswei.international" to Category.CASA,
        "com.sec.android.app.shealth" to Category.CASA,
        "com.huami.watch.hmwatchmanager" to Category.CASA,
        "com.hasz.gymrats.app" to Category.CASA,
        "br.com.fitastic.appaluno" to Category.CASA,
        "com.vgfit.timerplus" to Category.CASA,
        "com.strava" to Category.CASA,
        "com.samsung.android.app.watchmanager" to Category.CASA,
        "com.amazon.dee.app" to Category.CASA,
        "com.android.chrome" to Category.FERRAMENTAS,
        "com.sec.android.app.sbrowser" to Category.FERRAMENTAS,
        "com.brave.browser" to Category.FERRAMENTAS,
        "com.google.android.googlequicksearchbox" to Category.FERRAMENTAS,
        "com.x8bit.bitwarden" to Category.FERRAMENTAS,
        "com.sec.android.app.clockpackage" to Category.FERRAMENTAS,
        "com.google.android.deskclock" to Category.FERRAMENTAS,
        "com.sec.android.app.popupcalculator" to Category.FERRAMENTAS,
        "com.google.android.calculator" to Category.FERRAMENTAS,
        "com.sec.android.app.myfiles" to Category.FERRAMENTAS,
        "com.google.android.apps.nbu.files" to Category.FERRAMENTAS,
        "com.sec.android.daemonapp" to Category.FERRAMENTAS,
        "com.samsung.android.app.find" to Category.FERRAMENTAS,
        "com.google.android.projection.gearhead" to Category.FERRAMENTAS,
        "com.examobile.bubblelevel" to Category.FERRAMENTAS,
        "com.android.settings" to Category.AJUSTES,
        "com.android.vending" to Category.AJUSTES,
        "com.sec.android.app.samsungapps" to Category.AJUSTES,
        "com.samsung.android.goodlock" to Category.AJUSTES,
        "com.samsung.android.qstuner" to Category.AJUSTES,
        "com.samsung.systemui.navillera" to Category.AJUSTES,
        "com.samsung.systemui.notilus" to Category.AJUSTES,
        "com.samsung.android.themedesigner" to Category.AJUSTES,
        "com.samsung.android.app.cameraassistant" to Category.AJUSTES,
        "com.samsung.android.app.homestar" to Category.AJUSTES,
        "com.samsung.systemui.lockstar" to Category.AJUSTES,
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

    /**
     * Silhueta escura do ícone do app (para apps sem desenho próprio):
     * 1) a camada monocromática (ícones temáticos do Android 13+);
     * 2) senão, a frente do ícone adaptável pintada de escuro, se ela não for um bloco cheio;
     * 3) senão, o "miolo" do ícone colorido: tira a cor de fundo (a mais comum) e fica o desenho de dentro
     *    (é o que evita a bola preta dos ícones que são um círculo colorido com o logo dentro);
     * 4) se nada der certo, null (a gaveta mostra o desenho genérico).
     */
    private fun monoFor(key: String, icon: () -> android.graphics.drawable.Drawable?): ImageBitmap? {
        // guarda também o "não deu" (null), para não refazer a conta toda vez que a gaveta recarrega
        if (monoCache.containsKey(key)) return monoCache[key]
        return monoCache.getOrPut(key) {
            runCatching {
                val d = icon() ?: return@runCatching null
                val adaptive = d as? AdaptiveIconDrawable
                // A camada adaptável tem 108dp com a área útil nos 72dp centrais: amplia para preencher.
                adaptive?.monochrome?.let { silhueta(it, zoom = true, conferir = false) }
                    ?: adaptive?.foreground?.let { silhueta(it, zoom = true, conferir = true) }
                    ?: miolo(d, zoom = adaptive != null)
            }.getOrNull()
        }
    }

    private fun desenhar(src: android.graphics.drawable.Drawable, zoom: Boolean, tingir: Boolean): Bitmap {
        val dr = src.constantState?.newDrawable()?.mutate() ?: src.mutate()
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val extra = if (zoom) SIZE / 4 else -SIZE / 10
        dr.setBounds(-extra, -extra, SIZE + extra, SIZE + extra)
        if (tingir) {
            dr.setTintMode(android.graphics.PorterDuff.Mode.SRC_IN)
            dr.setTint(INK)
        }
        dr.draw(Canvas(bmp))
        return bmp
    }

    private fun silhueta(src: android.graphics.drawable.Drawable, zoom: Boolean, conferir: Boolean): ImageBitmap? {
        val bmp = desenhar(src, zoom, tingir = true)
        if (conferir && !forma(bmp)) return null
        return bmp.asImageBitmap()
    }

    /** Ícone colorido sem a cor de fundo: o que for bem diferente da cor mais comum vira tinta escura. */
    private fun miolo(src: android.graphics.drawable.Drawable, zoom: Boolean): ImageBitmap? {
        val bmp = desenhar(src, zoom, tingir = false)
        val px = IntArray(SIZE * SIZE)
        bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        // cor de fundo = a cor (arredondada) mais frequente entre os pontos opacos
        val contagem = HashMap<Int, Int>()
        for (c in px) {
            if ((c ushr 24) < 200) continue
            val q = c and 0x00F0F0F0
            contagem[q] = (contagem[q] ?: 0) + 1
        }
        val fundo = contagem.maxByOrNull { it.value }?.key ?: return null
        val fr = (fundo shr 16) and 0xFF
        val fg = (fundo shr 8) and 0xFF
        val fb = fundo and 0xFF
        for (i in px.indices) {
            val c = px[i]
            val a = c ushr 24
            if (a < 128) { px[i] = 0; continue }
            val dist = kotlin.math.abs(((c shr 16) and 0xFF) - fr) +
                kotlin.math.abs(((c shr 8) and 0xFF) - fg) +
                kotlin.math.abs((c and 0xFF) - fb)
            px[i] = if (dist > 96) INK else 0
        }
        bmp.setPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        if (!forma(bmp)) return null
        return bmp.asImageBitmap()
    }

    /**
     * Confere se a silhueta é um desenho e não um bloco: nem quase vazia, nem cheia demais,
     * nem preenchendo quase toda a sua caixa (círculo ou quadrado cheio = a "bola preta").
     */
    private fun forma(bmp: Bitmap): Boolean {
        val px = IntArray(SIZE * SIZE)
        bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        var cheios = 0
        var x0 = SIZE; var y0 = SIZE; var x1 = -1; var y1 = -1
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            if ((px[y * SIZE + x] ushr 24) > 128) {
                cheios++
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
        }
        val total = SIZE * SIZE
        if (cheios < total * 0.02f || cheios > total * 0.55f) return false
        val caixa = (x1 - x0 + 1) * (y1 - y0 + 1)
        // um círculo cheio ocupa ~78% da caixa; um logo de verdade, bem menos
        return cheios < caixa * 0.68f
    }

    private companion object {
        /** Mesma cor da tinta do launcher (Palette.Ink). */
        const val INK = 0xFF121417.toInt()
        const val SIZE = 144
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

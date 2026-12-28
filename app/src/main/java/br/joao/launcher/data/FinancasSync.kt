package br.joao.launcher.data

import android.content.Context
import android.database.ContentObserver
import android.os.Environment
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * Ponte do Finanças com o PC (ilha do GNOME) via Syncthing.
 *
 * O launcher não guarda nada: só espelha o resumo e aplica os lançamentos que vêm do PC,
 * usando o canal que já existe ([Financas.resumo] / [Financas.lancar], liberado por assinatura).
 *
 * Dois arquivos numa pasta sincronizada (Syncthing) entre celular e PC:
 *  - resumo.json            (celular → PC): regravado quando o Finanças muda.
 *  - lancamentos-pc.jsonl   (PC → celular): uma linha por lançamento feito na ilha.
 */
object FinancasPrefs {
    private const val FILE = "financas_sync"
    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun ativo(c: Context): Boolean = sp(c).getBoolean("ativo", false)
    fun setAtivo(c: Context, v: Boolean) = sp(c).edit().putBoolean("ativo", v).apply()

    /** Pasta sincronizada; a mesma deve ser configurada no Syncthing. */
    fun pasta(c: Context): String =
        sp(c).getString("pasta", null)
            ?: File(Environment.getExternalStorageDirectory(), "Sync/Financas").absolutePath

    fun setPasta(c: Context, p: String) = sp(c).edit().putString("pasta", p).apply()

    fun aplicados(c: Context): Set<String> = sp(c).getStringSet("aplicados", emptySet()) ?: emptySet()
    fun addAplicado(c: Context, id: String) =
        sp(c).edit().putStringSet("aplicados", aplicados(c) + id).apply()
}

class FinancasBridge(private val ctx: Context) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val handler = Handler(Looper.getMainLooper())
    private var obs: ContentObserver? = null
    private var fileObs: FileObserver? = null
    private var rodando = false

    fun start() {
        if (rodando || !FinancasPrefs.ativo(ctx) || !Financas.instalado(ctx)) return
        rodando = true
        val pasta = File(FinancasPrefs.pasta(ctx))
        runCatching { pasta.mkdirs() }

        // Finanças mudou → regrava o resumo.json
        obs = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = escreverResumo()
        }.also { runCatching { ctx.contentResolver.registerContentObserver(Financas.URI, true, it) } }
        escreverResumo()

        // Chegou lançamento do PC (Syncthing gravou o arquivo) → aplica
        aplicarPendentes()
        fileObs = object : FileObserver(pasta, CLOSE_WRITE or MOVED_TO or CREATE) {
            override fun onEvent(event: Int, path: String?) {
                if (path == INBOX) aplicarPendentes()
            }
        }.also { runCatching { it.startWatching() } }
    }

    fun stop() {
        rodando = false
        obs?.let { runCatching { ctx.contentResolver.unregisterContentObserver(it) } }
        obs = null
        fileObs?.let { runCatching { it.stopWatching() } }
        fileObs = null
    }

    private fun escreverResumo() {
        scope.launch {
            val raw = Financas.resumoRaw(ctx) ?: return@launch
            runCatching {
                val pasta = File(FinancasPrefs.pasta(ctx)).apply { mkdirs() }
                val tmp = File(pasta, "$RESUMO.tmp")
                tmp.writeText(raw)
                tmp.renameTo(File(pasta, RESUMO))
            }
        }
    }

    private fun aplicarPendentes() {
        scope.launch {
            val f = File(FinancasPrefs.pasta(ctx), INBOX)
            if (!f.exists()) return@launch
            val aplicados = FinancasPrefs.aplicados(ctx)
            var mudou = false
            for (ln in runCatching { f.readLines() }.getOrDefault(emptyList())) {
                val t = ln.trim()
                if (t.isEmpty()) continue
                val j = runCatching { JSONObject(t) }.getOrNull() ?: continue
                val id = j.optString("id")
                if (id.isEmpty() || id in aplicados) continue
                val cartao = if (j.isNull("cartaoId")) null else j.optLong("cartaoId").takeIf { it > 0 }
                val l = FinLancamento(
                    receita = j.optString("tipo") == "receita",
                    valor = j.optLong("valor"),
                    descricao = j.optString("descricao"),
                    pessoaId = j.optLong("pessoaId"),
                    categoriaId = j.optLong("categoriaId"),
                    forma = j.optString("forma", "PIX"),
                    cartaoId = cartao,
                    parcelas = j.optInt("parcelas", 1),
                    adiantar = j.optInt("adiantar", 0),
                    mes = if (j.has("mes")) j.optInt("mes") else null,
                )
                // marca como aplicado antes de tentar, para nunca duplicar numa corrida de eventos
                FinancasPrefs.addAplicado(ctx, id)
                if (Financas.lancar(ctx, l).isSuccess) mudou = true
            }
            if (mudou) escreverResumo()
        }
    }

    companion object {
        private const val RESUMO = "resumo.json"
        private const val INBOX = "lancamentos-pc.jsonl"
    }
}

package br.joao.launcher.data

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

/*
 * Atalho do app Finanças (com.joao.financas) na tela inicial.
 * O launcher não guarda nenhum dado financeiro: lê o resumo e envia lançamentos pelo canal do app,
 * liberado só para a chave deste launcher (permissão "knownSigner" no Finanças 0.6.0).
 */

data class FinPessoa(val id: Long, val nome: String, val valor: Long)
/** situacao: "fechada", "aberta" ou "sem gastos" no mês do painel (Finanças 0.7.0). */
data class FinCartao(val id: Long, val nome: String, val valor: Long, val faturaAberta: Int, val situacao: String)
data class FinCategoria(val id: Long, val nome: String, val receita: Boolean)
data class FinUltimo(val descricao: String, val valor: Long, val parcelas: Int, val receita: Boolean, val pessoa: String, val origem: String)

data class FinResumo(
    val mes: String,
    val gasto: Long,
    /** Soma das faturas dos cartões no mês do painel. */
    val totalCartoes: Long,
    /** Cartões com gasto ainda abertos no mês (o mês só vira quando essa lista esvazia). */
    val faltam: List<String>,
    val entrou: Long,
    val sobra: Long,
    val pessoas: List<FinPessoa>,
    val cartoes: List<FinCartao>,
    val semCartao: Long,
    val ultimos: List<FinUltimo>,
    val categorias: List<FinCategoria>,
    val mesAtual: Int,
)

sealed interface FinEstado {
    data object Carregando : FinEstado
    data class Pronto(val r: FinResumo) : FinEstado
    data class Indisponivel(val motivo: String) : FinEstado
}

/** O que o painel manda para o Finanças gravar. */
data class FinLancamento(
    val receita: Boolean,
    val valor: Long,
    val descricao: String,
    val pessoaId: Long,
    val categoriaId: Long,
    /** "CARTAO", "PIX" ou "DEBITO" (só despesa). */
    val forma: String,
    val cartaoId: Long?,
    val parcelas: Int,
    /** Meses depois da fatura sugerida (0 = a aberta). Negativo joga para trás. */
    val adiantar: Int,
    /**
     * Mês de destino (ano * 12 + mês - 1), quando o lançamento não é para o mês sugerido.
     * Receita lançada num mês já fechado entra por aqui: o [adiantar] vai junto, para o
     * Finanças antigo continuar entendendo, mas é este número que não deixa dúvida.
     */
    val mes: Int? = null,
)

object Financas {
    const val PKG = "com.joao.financas"
    val URI: Uri = Uri.parse("content://com.joao.financas.atalho")

    private val reaisFmt = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))
    fun reais(centavos: Long): String = reaisFmt.format(centavos / 100.0).replace(' ', ' ')

    private val NOMES = listOf("Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez")
    /** Mês do Finanças (ano * 12 + mês - 1) como "nov/26". */
    fun mesCurto(m: Int): String = "${NOMES[m % 12].lowercase()}/${(m / 12 % 100).toString().padStart(2, '0')}"

    fun instalado(ctx: Context): Boolean = runCatching { ctx.packageManager.getPackageInfo(PKG, 0); true }.getOrDefault(false)

    private fun motivo(e: Throwable): String = when (e) {
        is SecurityException -> "Sem permissão: reinstale o launcher depois do Finanças 0.6.0"
        is IllegalArgumentException -> "Atualize o Finanças para a versão 0.6.0"
        else -> "O Finanças não respondeu"
    }

    suspend fun resumo(ctx: Context): FinEstado = withContext(Dispatchers.IO) {
        if (!instalado(ctx)) return@withContext FinEstado.Indisponivel("O app Finanças não está instalado")
        try {
            val b = ctx.contentResolver.call(URI, "resumo", null, null)
                ?: return@withContext FinEstado.Indisponivel("Atualize o Finanças para a versão 0.6.0")
            FinEstado.Pronto(ler(JSONObject(b.getString("json") ?: "{}")))
        } catch (e: Exception) {
            FinEstado.Indisponivel(motivo(e))
        }
    }

    /** JSON cru do resumo (o mesmo que o painel lê), para espelhar no arquivo do Syncthing. */
    suspend fun resumoRaw(ctx: Context): String? = withContext(Dispatchers.IO) {
        if (!instalado(ctx)) return@withContext null
        runCatching { ctx.contentResolver.call(URI, "resumo", null, null)?.getString("json") }.getOrNull()
    }

    /** Sucesso = mês em que o lançamento caiu ("nov/26"); falha = a mensagem para mostrar. */
    suspend fun lancar(ctx: Context, l: FinLancamento): Result<String> = withContext(Dispatchers.IO) {
        try {
            val extras = Bundle().apply {
                putString("tipo", if (l.receita) "receita" else "despesa")
                putLong("valor", l.valor)
                putString("descricao", l.descricao)
                putLong("pessoaId", l.pessoaId)
                putLong("categoriaId", l.categoriaId)
                putString("forma", l.forma)
                putLong("cartaoId", l.cartaoId ?: -1L)
                putInt("parcelas", l.parcelas)
                putInt("adiantar", l.adiantar)
                if (l.mes != null) putInt("mes", l.mes)
            }
            val b = ctx.contentResolver.call(URI, "lancar", null, extras) ?: return@withContext Result.failure(Exception("O Finanças não respondeu"))
            if (b.getBoolean("ok")) Result.success(b.getString("mes") ?: "")
            else Result.failure(Exception(b.getString("erro") ?: "Não deu para lançar"))
        } catch (e: Exception) {
            Result.failure(Exception(motivo(e)))
        }
    }

    private fun JSONArray.objs(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    private fun ler(j: JSONObject) = FinResumo(
        mes = j.optString("mes"),
        gasto = j.optLong("gasto"),
        totalCartoes = j.optLong("totalCartoes", j.optLong("gasto")),
        faltam = j.optJSONArray("faltam")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
        entrou = j.optLong("entrou"),
        sobra = j.optLong("sobra"),
        pessoas = j.optJSONArray("pessoas")?.objs().orEmpty().map { FinPessoa(it.optLong("id"), it.optString("nome"), it.optLong("valor")) },
        cartoes = j.optJSONArray("cartoes")?.objs().orEmpty().map { FinCartao(it.optLong("id"), it.optString("nome"), it.optLong("valor"), it.optInt("faturaAberta"), it.optString("situacao", "aberta")) },
        semCartao = j.optLong("semCartao"),
        ultimos = j.optJSONArray("ultimos")?.objs().orEmpty().map {
            FinUltimo(it.optString("descricao"), it.optLong("valor"), it.optInt("parcelas", 1), it.optBoolean("receita"), it.optString("pessoa"), it.optString("origem"))
        },
        categorias = j.optJSONArray("categorias")?.objs().orEmpty().map { FinCategoria(it.optLong("id"), it.optString("nome"), it.optString("tipo") == "RECEITA") },
        mesAtual = j.optInt("mesAtual"),
    )
}

/** Guarda o último resumo e se atualiza sozinho quando o Finanças avisa que algo mudou. */
class FinancasRepository(private val ctx: Context) {
    private val _estado = MutableStateFlow<FinEstado>(FinEstado.Carregando)
    val estado: StateFlow<FinEstado> = _estado

    @Volatile private var sujo = true
    private var observando = false
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { sujo = true }
    }

    /** Lê de novo só se algo mudou desde a última leitura (ou se [forcar]). */
    suspend fun carregar(forcar: Boolean = false) {
        if (!observando && Financas.instalado(ctx)) {
            observando = runCatching { ctx.contentResolver.registerContentObserver(Financas.URI, true, observer); true }.getOrDefault(false)
        }
        if (!forcar && !sujo && _estado.value is FinEstado.Pronto) return
        val novo = Financas.resumo(ctx)
        _estado.value = novo
        sujo = novo !is FinEstado.Pronto
    }
}

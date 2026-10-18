package br.joao.launcher.share

import android.content.Context
import android.widget.Toast
import br.joao.launcher.data.CasaClient
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Manda um pedido de música ao Echo e acompanha até começar a tocar, avisando por mensagem.
 * Usado pelo "Tocar no Echo" do compartilhar e pelo botão "Echo" do cartão Casa.
 */
object EchoSend {
    private val scope = MainScope()

    fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

    /**
     * [path] = pedido ao Echo (ex.: "/music?play_url=..."). [onAccepted] roda quando o Echo aceitou
     * (ex.: pausar a música no celular).
     */
    fun send(ctx: Context, path: String, startMsg: String, onAccepted: () -> Unit = {}) {
        val casa = CasaClient(ctx)
        if (casa.host == null) {
            toast(ctx, "Echo ainda não encontrado: abra o cartão Casa na tela inicial uma vez")
            return
        }
        toast(ctx, startMsg)
        scope.launch {
            val first = casa.call(path)
            if (first == null) {
                toast(ctx, "O Echo não respondeu (está ligado e na mesma rede?)")
                return@launch
            }
            if (!first.optBoolean("ok", true)) {
                toast(ctx, "O Echo recusou: ${first.optString("error")}")
                return@launch
            }
            onAccepted()
            val n = first.optJSONObject("music")?.optJSONObject("request")?.optInt("n") ?: 0
            // Acompanha o pedido por até 40 s
            repeat(27) {
                delay(1500)
                val req = casa.call("/status")?.optJSONObject("music")?.optJSONObject("request")
                    ?: return@repeat
                if (req.optInt("n") != n) return@launch // chegou outro pedido depois
                val name = listOf(req.optString("title"), req.optString("artist"))
                    .filter { it.isNotBlank() }.joinToString(" · ")
                // Teste da 3.1.4: mostra se o Echo achou pelo código exato ou pelo nome
                val via = when (req.optString("via")) {
                    "codigo" -> " [pelo código]"
                    "nome" -> " [pelo nome]"
                    else -> ""
                }
                when (req.optString("state")) {
                    "tocando" -> { toast(ctx, "Tocando no Echo: $name$via"); return@launch }
                    "tocando_lista" -> {
                        val what = req.optString("artist") // "playlist", "álbum", "playlist aleatória"...
                        val title = req.optString("title")
                        toast(ctx, if (title.isNotBlank()) "Tocando no Echo ($what): $title" else "Tocando no Echo: $what")
                        return@launch
                    }
                    "outra_versao" -> { toast(ctx, "Tocando no Echo (versão parecida): $name$via"); return@launch }
                    "falhou" -> { toast(ctx, "O Echo não conseguiu tocar essa música"); return@launch }
                    "sem_metrolist" -> { toast(ctx, "O Metrolist não está instalado no Echo"); return@launch }
                }
            }
            toast(ctx, "O Echo está demorando para começar a tocar")
        }
    }
}

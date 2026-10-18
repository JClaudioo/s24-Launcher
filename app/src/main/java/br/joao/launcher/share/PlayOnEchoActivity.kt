package br.joao.launcher.share

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import br.joao.launcher.data.CasaClient
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Tocar no Echo" no menu de compartilhar (YouTube Music, YouTube...).
 * Não tem tela: manda o link para o Echo, fecha na hora e avisa por mensagem quando começar a tocar.
 */
class PlayOnEchoActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = listOfNotNull(
            intent?.getStringExtra(Intent.EXTRA_TEXT),
            intent?.dataString,
        ).joinToString(" ")
        val link = LINK.find(text)?.value
        finish()
        if (link == null) {
            toast(applicationContext, "Não achei um link de música para mandar ao Echo")
            return
        }
        send(applicationContext, link)
    }

    companion object {
        private val LINK = Regex("https?://\\S*(youtube\\.com|youtu\\.be)\\S*")
        private val scope = MainScope()

        private fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

        fun send(ctx: Context, link: String) {
            val casa = CasaClient(ctx)
            if (casa.host == null) {
                toast(ctx, "Echo ainda não encontrado: abra o cartão Casa na tela inicial uma vez")
                return
            }
            toast(ctx, "Mandando para o Echo…")
            scope.launch {
                val first = casa.call("/music?play_url=${casa.encode(link)}")
                if (first == null) {
                    toast(ctx, "O Echo não respondeu (está ligado e na mesma rede?)")
                    return@launch
                }
                if (!first.optBoolean("ok", true)) {
                    toast(ctx, "O Echo recusou: ${first.optString("error")}")
                    return@launch
                }
                val n = first.optJSONObject("music")?.optJSONObject("request")?.optInt("n") ?: 0
                // Acompanha o pedido por até 40 s
                repeat(27) {
                    delay(1500)
                    val req = casa.call("/status")?.optJSONObject("music")?.optJSONObject("request")
                        ?: return@repeat
                    if (req.optInt("n") != n) return@launch // chegou outro pedido depois
                    val name = listOf(req.optString("title"), req.optString("artist"))
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    when (req.optString("state")) {
                        "tocando" -> { toast(ctx, "Tocando no Echo: $name"); return@launch }
                        "tocando_lista" -> {
                            val what = req.optString("artist") // "playlist", "álbum", "playlist aleatória"...
                            val title = req.optString("title")
                            toast(ctx, if (title.isNotBlank()) "Tocando no Echo ($what): $title" else "Tocando no Echo: $what")
                            return@launch
                        }
                        "outra_versao" -> { toast(ctx, "Tocando no Echo (versão parecida): $name"); return@launch }
                        "falhou" -> { toast(ctx, "O Echo não conseguiu tocar essa música"); return@launch }
                        "sem_metrolist" -> { toast(ctx, "O Metrolist não está instalado no Echo"); return@launch }
                    }
                }
                toast(ctx, "O Echo está demorando para começar a tocar")
            }
        }
    }
}

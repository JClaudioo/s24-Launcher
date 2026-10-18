package br.joao.launcher.share

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import br.joao.launcher.data.CasaClient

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

        private fun toast(ctx: Context, msg: String) = EchoSend.toast(ctx, msg)

        fun send(ctx: Context, link: String) {
            val casa = CasaClient(ctx)
            EchoSend.send(ctx, "/music?play_url=${casa.encode(link)}", "Mandando para o Echo…")
        }
    }
}

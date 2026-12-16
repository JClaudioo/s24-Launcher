package br.joao.launcher.painel

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Atalho antigo do painel: agora só leva para a tela de configuração
 * (que cuida de ligar/desligar e da permissão). Mantido para os atalhos
 * já fixados continuarem funcionando.
 */
class PainelActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, PainelConfigActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
    }
}

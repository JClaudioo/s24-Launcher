package br.joao.launcher.painel

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/**
 * Liga o painel lateral. Se faltar a permissão de "aparecer sobre outros apps",
 * leva o João até a tela certa e liga assim que ele voltar.
 * Para desligar: ação "Desligar" na notificação do painel.
 */
class PainelActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PainelPrefs.setAtivo(this, true)
    }

    override fun onResume() {
        super.onResume()
        if (Settings.canDrawOverlays(this)) {
            PainelService.garantir(this)
            Toast.makeText(this, "Painel lateral ligado", Toast.LENGTH_SHORT).show()
            finish()
        } else {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"),
                ),
            )
            // quando ele voltar, onResume roda de novo e liga
        }
    }
}

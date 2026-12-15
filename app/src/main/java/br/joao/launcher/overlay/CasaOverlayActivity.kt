package br.joao.launcher.overlay

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/**
 * Trampolim transparente: abre o overlay flutuante do Casa.
 * Se ainda não tiver a permissão "Sobrepor a outros apps", leva o usuário para concedê-la.
 */
class CasaOverlayActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Permita \"Sobrepor a outros apps\" para usar o Casa flutuante", Toast.LENGTH_LONG).show()
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            finish()
            return
        }
        runCatching { startService(Intent(this, CasaOverlayService::class.java)) }
        finish()
    }
}

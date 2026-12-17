package br.joao.launcher.painel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Liga o painel lateral sozinho depois que o celular reinicia. */
class PainelBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            runCatching { PainelService.garantir(context) }
        }
    }
}

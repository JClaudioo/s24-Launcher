package br.joao.launcher.painel

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

/** Lanterna (sem precisar da permissão de câmera: setTorchMode é liberado). */
object Torch {
    private var id: String? = null
    var ligada = false
        private set
    private var registrado = false

    private fun idDaLanterna(cm: CameraManager): String? {
        if (id == null) id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        return id
    }

    /** Acompanha o estado real (se ligar/desligar por outro app). */
    fun observar(ctx: Context) {
        if (registrado) return
        val cm = ctx.getSystemService(CameraManager::class.java) ?: return
        runCatching {
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == idDaLanterna(cm)) ligada = enabled
                }
            }, null)
            registrado = true
        }
    }

    /** Alterna e devolve o novo estado. */
    fun alternar(ctx: Context): Boolean {
        val cm = ctx.getSystemService(CameraManager::class.java) ?: return false
        val cid = idDaLanterna(cm) ?: return false
        val novo = !ligada
        runCatching { cm.setTorchMode(cid, novo); ligada = novo }
        return ligada
    }
}

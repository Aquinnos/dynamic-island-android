package com.example.dynamicisland.modules

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import com.example.dynamicisland.state.IslandStateManager

class FlashlightController(
    context: Context,
    private val stateManager: IslandStateManager,
    // Wylaczony modul latarki nie publikuje wlaczenia; wylaczenie zawsze czysci stan.
    // Bramka chroni tez przed callbackiem sprzed unregisterTorchCallback.
    private val isEnabled: () -> Boolean = { true },
) {

    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private var torchCameraId: String? = null
    private var registered = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (enabled) {
                if (!isEnabled()) return
                torchCameraId = cameraId
                stateManager.setFlashlight(true)
            } else if (cameraId == torchCameraId) {
                stateManager.setFlashlight(false)
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torchCameraId) {
                torchCameraId = null
                stateManager.setFlashlight(false)
            }
        }
    }

    fun register() {
        if (registered) return
        cameraManager.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        registered = true
    }

    fun unregister() {
        if (!registered) return
        cameraManager.unregisterTorchCallback(torchCallback)
        registered = false
    }

    fun turnOff() {
        val cameraId = torchCameraId ?: return
        try {
            cameraManager.setTorchMode(cameraId, false)
        } catch (e: CameraAccessException) {
            // Torch nieosiagalny (np. kamera zajeta) - dioda i tak nie swieci
            stateManager.setFlashlight(false)
        }
    }
}
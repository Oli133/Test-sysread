package com.asnidev.sysreadout.system

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper

class Torch(context: Context) {
    private val cm = context.getSystemService(CameraManager::class.java)
    private var torchOn = false
    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            torchOn = enabled
        }
    }

    init {
        runCatching { cm.registerTorchCallback(callback, Handler(Looper.getMainLooper())) }
    }

    fun toggle(): Boolean {
        val camId = runCatching {
            cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull() ?: return false

        return runCatching {
            val next = !torchOn
            cm.setTorchMode(camId, next)
            torchOn = next
            true
        }.getOrDefault(false)
    }

    fun isOn(): Boolean = torchOn
}

package com.asnidev.sysreadout.apps

import android.app.Activity
import android.content.pm.LauncherApps
import android.os.Bundle

class PinShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launcherApps = getSystemService(LauncherApps::class.java)
        val req = launcherApps.getPinItemRequest(intent)
        if (req != null && req.isValid) {
            req.accept()
        }
        finish()
    }
}

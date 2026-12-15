package com.asnidev.sysreadout

import android.app.Application
import com.asnidev.sysreadout.apps.AppRepository
import com.asnidev.sysreadout.apps.ContactRepository
import com.asnidev.sysreadout.apps.ShortcutRepository
import com.asnidev.sysreadout.data.SettingsStore
import com.asnidev.sysreadout.log.LogEngine
import com.asnidev.sysreadout.log.ProbeReader
import com.asnidev.sysreadout.monitor.ShizukuBridge
import com.asnidev.sysreadout.monitor.UsageSource
import com.asnidev.sysreadout.system.CrashGuard
import com.asnidev.sysreadout.system.Torch

class SysReadoutApp : Application() {
    lateinit var crashGuard: CrashGuard
        private set
    lateinit var store: SettingsStore
        private set
    lateinit var appRepo: AppRepository
        private set
    lateinit var shortcutRepo: ShortcutRepository
        private set
    lateinit var contactRepo: ContactRepository
        private set
    lateinit var usageSource: UsageSource
        private set
    lateinit var shizuku: ShizukuBridge
        private set
    lateinit var probeReader: ProbeReader
        private set
    lateinit var logEngine: LogEngine
        private set
    lateinit var torch: Torch
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        crashGuard = CrashGuard(this).apply { install() }
        store = SettingsStore(this)
        appRepo = AppRepository(this)
        shortcutRepo = ShortcutRepository(this)
        contactRepo = ContactRepository(this)
        usageSource = UsageSource(this)
        shizuku = ShizukuBridge(this)
        probeReader = ProbeReader(this, usageSource, shizuku)
        logEngine = LogEngine(probeReader, usageSource, shizuku, appRepo)
        torch = Torch(this)
    }

    companion object {
        lateinit var instance: SysReadoutApp
            private set
    }
}

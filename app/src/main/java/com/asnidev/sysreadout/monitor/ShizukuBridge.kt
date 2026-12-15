package com.asnidev.sysreadout.monitor

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.asnidev.sysreadout.BuildConfig
import rikka.shizuku.Shizuku

enum class ShizukuState { OFF, NOT_INSTALLED, NOT_RUNNING, NO_PERMISSION, READY }

class ShizukuBridge(private val context: Context) {
    @Volatile
    private var service: IShellService? = null
    private var bound = false

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(context.packageName, ShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = IShellService.Stub.asInterface(binder)
            bound = true
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
        }
    }

    fun isInstalled(): Boolean = runCatching {
        val pm = context.packageManager
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo("moe.shizuku.privileged.api", PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo("moe.shizuku.privileged.api", 0)
        }
        true
    }.getOrDefault(false)

    fun state(enabled: Boolean): ShizukuState {
        if (!enabled) return ShizukuState.OFF
        if (!isInstalled()) return ShizukuState.NOT_INSTALLED
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return ShizukuState.NOT_RUNNING
        val perm = runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        if (!perm) return ShizukuState.NO_PERMISSION
        return ShizukuState.READY
    }

    fun requestPermission(code: Int = 1001) {
        runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(code)
            }
        }
    }

    fun addPermissionListener(listener: Shizuku.OnRequestPermissionResultListener) {
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
    }

    fun removePermissionListener(listener: Shizuku.OnRequestPermissionResultListener) {
        runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
    }

    fun ensureBound(enabled: Boolean) {
        if (state(enabled) == ShizukuState.READY && !bound) {
            runCatching { Shizuku.bindUserService(userServiceArgs, conn) }
        }
    }

    fun exec(cmd: String): String? = runCatching { service?.exec(cmd) }.getOrNull()
    fun readFile(path: String): String? = runCatching { service?.readFile(path) }.getOrNull()

    fun grantAppPermission(op: String): Boolean {
        val res = exec("appops set ${context.packageName} $op allow") ?: return false
        return !res.startsWith("ERR:")
    }

    fun unbind() {
        if (bound) {
            runCatching { Shizuku.unbindUserService(userServiceArgs, conn, true) }
            bound = false
            service = null
        }
    }
}

package com.asnidev.sysreadout.apps

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppEntry(
    val key: String,
    val pkg: String,
    val className: String,
    val label: String,
    val user: UserHandle,
    val isWork: Boolean,
    val uid: Int,
)

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val myUser = Process.myUserHandle()

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refresh()
        override fun onPackageAdded(packageName: String, user: UserHandle) = refresh()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refresh()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refresh()
    }

    init {
        runCatching { launcherApps.registerCallback(callback) }
        refresh()
    }

    fun refresh() {
        val profiles = runCatching { userManager.userProfiles }.getOrNull() ?: listOf(myUser)
        val entries = buildList {
            for (profile in profiles) {
                val activities = runCatching { launcherApps.getActivityList(null, profile) }.getOrNull() ?: continue
                val isWork = profile != myUser
                for (info in activities) {
                    val comp = info.componentName
                    val userId = profile.hashCode()
                    val key = "${comp.packageName}/${comp.className}#$userId"
                    val label = info.label?.toString()?.takeIf { it.isNotBlank() } ?: comp.packageName
                    val uid = runCatching { info.applicationInfo.uid }.getOrDefault(0)
                    add(
                        AppEntry(
                            key = key,
                            pkg = comp.packageName,
                            className = comp.className,
                            label = label,
                            user = profile,
                            isWork = isWork,
                            uid = uid,
                        ),
                    )
                }
            }
        }.sortedBy { it.label.lowercase() }
        _apps.value = entries
    }

    fun launch(entry: AppEntry): Boolean = runCatching {
        val comp = android.content.ComponentName(entry.pkg, entry.className)
        launcherApps.startMainActivity(comp, entry.user, null, null)
        true
    }.getOrElse {
        runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(entry.pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } ?: return@getOrElse false
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(entry: AppEntry) {
        runCatching {
            val comp = android.content.ComponentName(entry.pkg, entry.className)
            launcherApps.startAppDetailsActivity(comp, entry.user, null, null)
        }.onFailure {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", entry.pkg, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun uninstall(entry: AppEntry): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", entry.pkg, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun packageLabel(pkg: String): String = runCatching {
        val pm = context.packageManager
        val info = if (android.os.Build.VERSION.SDK_INT >= 33) {
            pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(pkg, 0)
        }
        pm.getApplicationLabel(info).toString()
    }.getOrDefault(pkg.substringAfterLast('.'))
}

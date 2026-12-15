package com.asnidev.sysreadout.apps

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ShortcutEntry(
    val key: String,
    val id: String,
    val pkg: String,
    val label: String,
    val user: UserHandle,
    val pinned: Boolean,
    val isWork: Boolean,
)

class ShortcutRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val myUser = Process.myUserHandle()

    private val _shortcuts = MutableStateFlow<List<ShortcutEntry>>(emptyList())
    val shortcuts: StateFlow<List<ShortcutEntry>> = _shortcuts.asStateFlow()

    fun refresh() {
        if (!launcherApps.hasShortcutHostPermission()) {
            _shortcuts.value = emptyList()
            return
        }
        val profiles = runCatching { userManager.userProfiles }.getOrNull() ?: listOf(myUser)
        val query = LauncherApps.ShortcutQuery().apply {
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST,
            )
        }
        val found = buildList {
            for (profile in profiles) {
                val list = runCatching { launcherApps.getShortcuts(query, profile) }.getOrNull() ?: continue
                val isWork = profile != myUser
                for (s: ShortcutInfo in list) {
                    val label = s.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                        ?: s.longLabel?.toString()?.takeIf { it.isNotBlank() }
                        ?: continue
                    add(
                        ShortcutEntry(
                            key = "${s.`package`}/${s.id}#${profile.hashCode()}",
                            id = s.id,
                            pkg = s.`package`,
                            label = label,
                            user = profile,
                            pinned = s.isPinned,
                            isWork = isWork,
                        ),
                    )
                }
            }
        }.sortedBy { it.label.lowercase() }
        _shortcuts.value = found
    }

    fun launch(entry: ShortcutEntry): Boolean = runCatching {
        launcherApps.startShortcut(entry.pkg, entry.id, null, null, entry.user)
        true
    }.getOrDefault(false)

    fun unpin(entry: ShortcutEntry) {
        if (!launcherApps.hasShortcutHostPermission()) return
        runCatching {
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(entry.pkg)
                setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            }
            val current = launcherApps.getShortcuts(query, entry.user)
                ?.map { it.id }
                ?.filter { it != entry.id }
                ?: return
            launcherApps.pinShortcuts(entry.pkg, current, entry.user)
            refresh()
        }
    }
}

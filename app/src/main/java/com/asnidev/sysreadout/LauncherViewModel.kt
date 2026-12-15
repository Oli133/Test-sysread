package com.asnidev.sysreadout

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.asnidev.sysreadout.apps.AppEntry
import com.asnidev.sysreadout.apps.ContactEntry
import com.asnidev.sysreadout.apps.ShortcutEntry
import com.asnidev.sysreadout.data.Backup
import com.asnidev.sysreadout.data.ContactAction
import com.asnidev.sysreadout.data.CustomFontInfo
import com.asnidev.sysreadout.data.Gesture
import com.asnidev.sysreadout.data.GestureAction
import com.asnidev.sysreadout.data.LaunchHistory
import com.asnidev.sysreadout.data.LauncherPrefs
import com.asnidev.sysreadout.data.LockMode
import com.asnidev.sysreadout.data.LogLayout
import com.asnidev.sysreadout.data.MonitorPrefs
import com.asnidev.sysreadout.data.Preset
import com.asnidev.sysreadout.data.StyleElement
import com.asnidev.sysreadout.data.Theme
import com.asnidev.sysreadout.data.UsageRecord
import com.asnidev.sysreadout.data.specFor
import com.asnidev.sysreadout.data.withOled
import com.asnidev.sysreadout.data.withSpec
import com.asnidev.sysreadout.log.BannerContext
import com.asnidev.sysreadout.log.LogFrame
import com.asnidev.sysreadout.monitor.DnsVpnService
import com.asnidev.sysreadout.system.LockService
import com.asnidev.sysreadout.system.SystemActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { HOME, DRAWER, SETTINGS }

sealed interface SettingsPage {
    data object Root : SettingsPage
    data object Log : SettingsPage
    data object Appearance : SettingsPage
    data class Element(val element: StyleElement) : SettingsPage
    data object Crt : SettingsPage
    data object Shizuku : SettingsPage
    data object About : SettingsPage
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SysReadoutApp
    private val store = app.store

    val prefs: StateFlow<LauncherPrefs> = store.prefsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, LauncherPrefs())

    val monitor: StateFlow<MonitorPrefs> = store.monitorFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, MonitorPrefs())

    val savedTheme: StateFlow<Theme> = store.themeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, Theme.DEFAULT)

    val userPresets: StateFlow<List<Preset>> = store.userPresetsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val history: StateFlow<Map<String, UsageRecord>> = store.historyFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val customFonts: StateFlow<List<CustomFontInfo>> = store.customFontsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val lockImagePath: StateFlow<String?> = store.lockImagePathFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _safeMode = MutableStateFlow(app.crashGuard.safeMode)
    val safeMode: StateFlow<Boolean> = _safeMode.asStateFlow()

    val effectiveTheme: StateFlow<Theme> = combine(savedTheme, prefs, _safeMode) { t, p, safe ->
        (if (safe) Theme.DEFAULT else t).withOled(p.oled)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Theme.DEFAULT)

    val apps: StateFlow<List<AppEntry>> = app.appRepo.apps
    val shortcuts: StateFlow<List<ShortcutEntry>> = app.shortcutRepo.shortcuts
    val contacts: StateFlow<List<ContactEntry>> = app.contactRepo.contacts

    private val _screen = MutableStateFlow(Screen.HOME)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _settingsStack = MutableStateFlow<List<SettingsPage>>(listOf(SettingsPage.Root))
    val settingsStack: StateFlow<List<SettingsPage>> = _settingsStack.asStateFlow()

    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private val _frame = MutableStateFlow(LogFrame())
    val frame: StateFlow<LogFrame> = _frame.asStateFlow()

    private val _menuCapacity = MutableStateFlow(12)
    val menuCapacity: StateFlow<Int> = _menuCapacity.asStateFlow()

    @Volatile
    private var feedCapacity = 40

    private val _previewLayout = MutableStateFlow<LogLayout?>(null)
    val previewLayout: StateFlow<LogLayout?> = _previewLayout.asStateFlow()

    private val _previewFeedTop = MutableStateFlow<Boolean?>(null)
    val previewFeedTop: StateFlow<Boolean?> = _previewFeedTop.asStateFlow()

    private var samplingJob: Job? = null
    private var visible = true

    init {
        viewModelScope.launch {
            delay(5000)
            app.crashGuard.markHealthy()
        }
        startSamplingLoop()
    }

    fun setVisible(isVisible: Boolean) {
        visible = isVisible
        if (isVisible) {
            app.appRepo.refresh()
            app.shortcutRepo.refresh()
            app.contactRepo.refresh()
            app.probeReader.startPassiveWatches()
            sampleOnce()
        } else {
            app.probeReader.stopPassiveWatches()
        }
    }

    private fun startSamplingLoop() {
        samplingJob?.cancel()
        samplingJob = viewModelScope.launch {
            while (isActive) {
                if (visible && !_safeMode.value && prefs.value.showLog) {
                    sampleOnce()
                }
                delay(prefs.value.logIntervalSec.coerceAtLeast(1) * 1000L)
            }
        }
    }

    fun sampleOnce() {
        if (_safeMode.value) return
        viewModelScope.launch(Dispatchers.IO) {
            val f = app.logEngine.sample(
                prefs = prefs.value,
                monitor = monitor.value,
                apps = apps.value,
                feedCapacity = feedCapacity,
                onShizukuHint = {
                    if (!monitor.value.shizukuTip) {
                        updateMonitor { it.copy(shizukuTip = true) }
                    }
                },
            )
            _frame.value = f
        }
    }

    fun updateFps(fps: Float) = app.probeReader.updateFps(fps)
    fun bannerContext(): BannerContext = app.probeReader.readBannerContext()

    fun setScreen(s: Screen) {
        if (s == Screen.DRAWER) {
            app.shortcutRepo.refresh()
            app.contactRepo.refresh()
        }
        _screen.value = s
    }

    fun pushSettings(page: SettingsPage) {
        _settingsStack.value = _settingsStack.value + page
    }

    fun popSettings() {
        val stack = _settingsStack.value
        if (stack.size > 1) _settingsStack.value = stack.dropLast(1)
        else _screen.value = Screen.HOME
    }

    fun resetSettings() {
        _settingsStack.value = listOf(SettingsPage.Root)
    }

    fun setMenuCapacity(cap: Int) {
        _menuCapacity.value = cap.coerceAtLeast(1)
    }

    fun setFeedCapacity(cap: Int) {
        feedCapacity = cap.coerceAtLeast(1)
    }

    fun updatePrefs(fn: (LauncherPrefs) -> LauncherPrefs) {
        viewModelScope.launch {
            store.updatePrefs(fn)
            sampleOnce()
        }
    }

    fun updateMonitor(fn: (MonitorPrefs) -> MonitorPrefs) {
        viewModelScope.launch {
            store.updateMonitor(fn)
            sampleOnce()
        }
    }

    fun updateTheme(fn: (Theme) -> Theme) {
        viewModelScope.launch { store.updateTheme(fn) }
    }

    fun appLabel(entry: AppEntry): String = prefs.value.renames[entry.key] ?: entry.label

    fun launchApp(entry: AppEntry): Boolean {
        val ok = app.appRepo.launch(entry)
        if (ok) {
            if (prefs.value.sortByHistory) {
                viewModelScope.launch { store.updateHistory { LaunchHistory.bump(it, "app:${entry.key}") } }
            }
            _screen.value = Screen.HOME
        } else {
            toast("can't open ${entry.label}")
        }
        return ok
    }

    fun launchAppKey(key: String): Boolean {
        val entry = apps.value.find { it.key == key } ?: return false
        return launchApp(entry)
    }

    fun launchShortcut(entry: ShortcutEntry): Boolean {
        val ok = app.shortcutRepo.launch(entry)
        if (ok) {
            if (prefs.value.sortByHistory) {
                viewModelScope.launch { store.updateHistory { LaunchHistory.bump(it, "sc:${entry.key}") } }
            }
            _screen.value = Screen.HOME
        } else {
            toast("can't open ${entry.label}")
        }
        return ok
    }

    fun openContact(entry: ContactEntry, action: ContactAction = prefs.value.contactAction): Boolean {
        val ok = app.contactRepo.open(entry, action)
        if (ok) _screen.value = Screen.HOME
        else toast("can't open contact")
        return ok
    }

    fun performGesture(g: Gesture) {
        when (g) {
            Gesture.None -> Unit
            is Gesture.App -> if (!launchAppKey(g.appKey)) toast("app not installed")
            is Gesture.Action -> when (g.action) {
                GestureAction.DRAWER -> setScreen(Screen.DRAWER)
                GestureAction.NOTIFICATIONS -> SystemActions.expandNotifications(app)
                GestureAction.QUICK_SETTINGS -> SystemActions.expandQuickSettings(app)
                GestureAction.LAUNCHER_SETTINGS -> {
                    resetSettings()
                    setScreen(Screen.SETTINGS)
                }
                GestureAction.LOCK -> triggerLock()
                GestureAction.FLASHLIGHT -> {
                    if (!app.torch.toggle()) toast("no camera flash available")
                }
                GestureAction.CAMERA -> if (!SystemActions.openCamera(app)) toast("no camera app")
                GestureAction.DIALER -> if (!SystemActions.openDialer(app)) toast("no dialer app")
                GestureAction.ALARMS -> if (!SystemActions.openAlarms(app)) toast("no clock app")
                GestureAction.CALENDAR -> if (!SystemActions.openCalendar(app)) toast("no calendar app")
            }
        }
    }

    fun triggerLock() {
        if (LockService.isEnabled(app)) {
            if (!LockService.lockScreen()) {
                toast("re-enable lock service in accessibility")
            }
        } else if (prefs.value.lockMode != LockMode.OFF) {
            _locked.value = true
        } else {
            toast("enable lock service or lock screen mode in settings")
        }
    }

    fun unlock() {
        _locked.value = false
    }

    fun openLockPreview() {
        _screen.value = Screen.HOME
        _locked.value = true
    }

    fun pinApp(key: String): Boolean {
        val cur = prefs.value.pinned
        if (key in cur) return true
        if (cur.size >= _menuCapacity.value) return false
        updatePrefs { it.copy(pinned = it.pinned + key) }
        return true
    }

    fun unpinApp(key: String) = updatePrefs { it.copy(pinned = it.pinned.filterNot { k -> k == key }) }

    fun movePinnedApp(key: String, delta: Int) = updatePrefs { p ->
        val list = p.pinned.toMutableList()
        val idx = list.indexOf(key)
        if (idx < 0) return@updatePrefs p
        val to = (idx + delta).coerceIn(0, list.lastIndex)
        if (to == idx) return@updatePrefs p
        list.removeAt(idx)
        list.add(to, key)
        p.copy(pinned = list)
    }

    fun renameApp(key: String, label: String) = updatePrefs { p ->
        val next = p.renames.toMutableMap()
        val trimmed = label.trim()
        if (trimmed.isEmpty()) next.remove(key) else next[key] = trimmed
        p.copy(renames = next)
    }

    fun hideApp(key: String) = updatePrefs { p ->
        p.copy(hidden = p.hidden + key, pinned = p.pinned.filterNot { it == key })
    }

    fun unhideApp(key: String) = updatePrefs { p -> p.copy(hidden = p.hidden - key) }

    fun uninstallApp(entry: AppEntry) {
        app.appRepo.uninstall(entry)
    }

    fun removeShortcut(entry: ShortcutEntry) {
        app.shortcutRepo.unpin(entry)
    }

    fun hideContact(lookupKey: String) = updatePrefs { p -> p.copy(hiddenContacts = p.hiddenContacts + lookupKey) }
    fun unhideContact(lookupKey: String) = updatePrefs { p -> p.copy(hiddenContacts = p.hiddenContacts - lookupKey) }
    fun clearHistory() = viewModelScope.launch { store.updateHistory { emptyMap() } }

    fun toggleLogRow(id: String) = updatePrefs { p ->
        val next = if (id in p.logRows) p.logRows - id else p.logRows + id
        p.copy(logRows = next)
    }

    fun moveLogRow(id: String, delta: Int) = updatePrefs { p ->
        val list = p.logRows.toMutableList()
        val idx = list.indexOf(id)
        if (idx < 0) return@updatePrefs p
        val to = (idx + delta).coerceIn(0, list.lastIndex)
        if (to == idx) return@updatePrefs p
        list.removeAt(idx)
        list.add(to, id)
        p.copy(logRows = list)
    }

    fun savePreset(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            store.updatePresets { list -> list.filterNot { it.name == clean } + Preset(clean, savedTheme.value) }
            toast("preset \"$clean\" saved")
        }
    }

    fun deletePreset(name: String) {
        viewModelScope.launch {
            store.updatePresets { list -> list.filterNot { it.name == name } }
            toast("preset deleted")
        }
    }

    fun importFont(uri: Uri, displayName: String, element: StyleElement) {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { store.importFontFromUri(uri, displayName) }
            if (info != null) {
                store.updateTheme { it.withSpec(element, it.specFor(element).copy(font = info.id)) }
                toast("imported ${info.name}")
            } else {
                toast("couldn't import font (max 8MB)")
            }
        }
    }

    fun deleteCustomFont(id: String) {
        viewModelScope.launch {
            store.deleteCustomFont(id)
            toast("font deleted")
        }
    }

    fun setLockWallpaper(uri: Uri?) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { store.saveLockWallpaper(uri) }
            toast(if (path != null) "lock image saved" else if (uri == null) "lock image cleared" else "couldn't read image")
        }
    }

    fun stopDnsVpn() {
        val intent = Intent(app, DnsVpnService::class.java).apply { action = DnsVpnService.ACTION_STOP }
        app.startService(intent)
        updateMonitor { it.copy(dnsVpn = false) }
    }

    fun startDnsVpnConfirmed() {
        app.startService(Intent(app, DnsVpnService::class.java))
        updateMonitor { it.copy(dnsVpn = true) }
    }

    fun leaveSafeMode() {
        app.crashGuard.leaveSafeMode()
        _safeMode.value = false
        sampleOnce()
        toast("resumed normal mode")
    }

    fun exportBackupJson(): String = Backup.exportJson(
        prefs.value,
        monitor.value,
        savedTheme.value,
        userPresets.value,
        history.value,
        customFonts.value,
    )

    fun restoreBackupJson(raw: String) {
        viewModelScope.launch {
            val parsed = Backup.parseJson(raw)
            parsed.onSuccess { b ->
                b.fonts.forEach { (info, bytes) -> store.saveCustomFontBytes(info, bytes) }
                store.updatePrefs { cur ->
                    b.prefs.copy(
                        hiddenContacts = cur.hiddenContacts,
                        lockMode = cur.lockMode,
                        snapshotPrivate = cur.snapshotPrivate,
                    )
                }
                store.updateMonitor { b.monitor }
                store.updateTheme { b.theme }
                store.updatePresets { b.userPresets }
                store.updateHistory { b.history }
                toast("backup restored")
            }.onFailure {
                toast("invalid backup file")
            }
        }
    }

    fun toast(msg: String) {
        Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
    }
}

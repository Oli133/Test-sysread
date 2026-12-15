package com.asnidev.sysreadout.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.asnidev.sysreadout.LauncherViewModel
import com.asnidev.sysreadout.SettingsPage
import com.asnidev.sysreadout.apps.AppEntry
import com.asnidev.sysreadout.apps.ContactEntry
import com.asnidev.sysreadout.data.ContactAction
import com.asnidev.sysreadout.data.CustomFontInfo
import com.asnidev.sysreadout.data.EntryStyle
import com.asnidev.sysreadout.data.Gesture
import com.asnidev.sysreadout.data.GestureAction
import com.asnidev.sysreadout.data.HAlign
import com.asnidev.sysreadout.data.LauncherPrefs
import com.asnidev.sysreadout.data.LockMode
import com.asnidev.sysreadout.data.MonitorPrefs
import com.asnidev.sysreadout.data.Preset
import com.asnidev.sysreadout.data.Theme
import com.asnidev.sysreadout.data.VAlign
import com.asnidev.sysreadout.system.LockService
import com.asnidev.sysreadout.system.SystemActions

@Composable
fun SettingsScreen(
    vm: LauncherViewModel,
    stack: List<SettingsPage>,
    prefs: LauncherPrefs,
    monitor: MonitorPrefs,
    theme: Theme,
    userPresets: List<Preset>,
    customFonts: List<CustomFontInfo>,
    apps: List<AppEntry>,
    contacts: List<ContactEntry>,
    safeMode: Boolean,
    lockImagePath: String?,
    menuCapacity: Int,
    onClose: () -> Unit,
) {
    BackHandler { vm.popSettings() }

    val current = stack.lastOrNull() ?: SettingsPage.Root
    val path = when (current) {
        SettingsPage.Root -> emptyList()
        SettingsPage.Log -> listOf("log")
        SettingsPage.Appearance -> listOf("appearance")
        SettingsPage.Crt -> listOf("appearance", "crt")
        is SettingsPage.Element -> listOf("appearance", current.element.title)
        SettingsPage.Shizuku -> listOf("log", "shizuku")
        SettingsPage.About -> listOf("about")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SettingsColors.Bg)
            .systemBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        SettingsHeader(
            path = path,
            onBack = if (stack.size > 1) { { vm.popSettings() } } else null,
            onClose = onClose,
        )
        HorizontalDivider(color = SettingsColors.Muted.copy(alpha = 0.25f))
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            when (current) {
                SettingsPage.Root -> RootPage(vm, prefs, apps, contacts, safeMode, lockImagePath, menuCapacity)
                SettingsPage.Log -> LogPage(vm, prefs, monitor)
                SettingsPage.Appearance -> AppearancePage(vm, prefs, theme, userPresets, customFonts)
                is SettingsPage.Element -> ElementPage(vm, current.element, theme, customFonts)
                SettingsPage.Crt -> CrtPage(vm, theme)
                SettingsPage.Shizuku -> ShizukuPage(vm, monitor)
                SettingsPage.About -> AboutPage(vm)
            }
        }
    }
}

@Composable
private fun RootPage(
    vm: LauncherViewModel,
    prefs: LauncherPrefs,
    apps: List<AppEntry>,
    contacts: List<ContactEntry>,
    safeMode: Boolean,
    lockImagePath: String?,
    menuCapacity: Int,
) {
    val context = LocalContext.current
    var pickingGesture by remember { mutableStateOf<String?>(null) }
    var pickingAppFor by remember { mutableStateOf<String?>(null) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<String?>(null) }

    val contactsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.updatePrefs { it.copy(searchContacts = true) }
        else vm.toast("contacts permission denied")
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setLockWallpaper(uri)
    }

    val exportDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(vm.exportBackupJson()) }
                vm.toast("backup saved")
            }.onFailure { vm.toast("export failed") }
        }
    }

    val importDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { pendingRestore = it }
        }
    }

    val appByKey = remember(apps) { apps.associateBy { it.key } }
    val contactByKey = remember(contacts) { contacts.associateBy { it.lookupKey } }

    fun gestureSummary(g: Gesture): String = when (g) {
        Gesture.None -> "nothing"
        is Gesture.App -> appByKey[g.appKey]?.let(vm::appLabel) ?: "(missing)"
        is Gesture.Action -> g.action.title
    }

    if (safeMode) {
        Section("safe mode")
        Note("live backdrop and custom theme are paused after startup crashes.")
        SettingRow("resume normal mode", "resume", onClick = { vm.leaveSafeMode() })
    }

    Section("screens")
    Toggle("show clock", prefs.showClock) { v -> vm.updatePrefs { it.copy(showClock = v) } }
    Toggle("show date", prefs.showDate) { v -> vm.updatePrefs { it.copy(showDate = v) } }
    Toggle("show live log", prefs.showLog) { v -> vm.updatePrefs { it.copy(showLog = v) } }
    LinkRow("log (banner, rows, sampling)", "${prefs.logRows.size} rows ›") { vm.pushSettings(SettingsPage.Log) }
    LinkRow("appearance (presets, crt, fonts)") { vm.pushSettings(SettingsPage.Appearance) }

    Section("home")
    Cycle("entry style", prefs.entryStyle, EntryStyle.entries) { v -> vm.updatePrefs { it.copy(entryStyle = v) } }
    Cycle("horizontal alignment", prefs.hAlign, HAlign.entries) { v -> vm.updatePrefs { it.copy(hAlign = v) } }
    Cycle("vertical alignment", prefs.vAlign, VAlign.entries) { v -> vm.updatePrefs { it.copy(vAlign = v) } }
    Note("pinned apps: ${prefs.pinned.size} / $menuCapacity slots fit on this screen.")

    Section("lock screen")
    Cycle("mode", prefs.lockMode, LockMode.entries) { v -> vm.updatePrefs { it.copy(lockMode = v) } }
    if (prefs.lockMode == LockMode.SNAPSHOT) {
        Toggle("snapshot hides private info", prefs.snapshotPrivate) { v -> vm.updatePrefs { it.copy(snapshotPrivate = v) } }
    }
    if (prefs.lockMode == LockMode.IMAGE) {
        SettingRow("wallpaper image", if (lockImagePath != null) "change ›" else "pick ›", onClick = {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        })
        if (lockImagePath != null) {
            SettingRow("remove wallpaper image", "clear", onClick = { vm.setLockWallpaper(null) })
        }
    }
    if (prefs.lockMode != LockMode.OFF) {
        SettingRow("preview lock screen", "open ›", onClick = { vm.openLockPreview() })
    }

    Section("drawer")
    Toggle("open keyboard automatically", prefs.autoKeyboard) { v -> vm.updatePrefs { it.copy(autoKeyboard = v) } }
    Toggle("open single match", prefs.autoLaunch) { v -> vm.updatePrefs { it.copy(autoLaunch = v) } }
    Toggle("frequent apps first", prefs.sortByHistory) { v -> vm.updatePrefs { it.copy(sortByHistory = v) } }
    Toggle("app shortcuts", prefs.appShortcuts) { v -> vm.updatePrefs { it.copy(appShortcuts = v) } }
    Toggle("search the web", prefs.webSearch) { v -> vm.updatePrefs { it.copy(webSearch = v) } }
    Toggle("search contacts", prefs.searchContacts) { v ->
        if (v && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            contactsPerm.launch(Manifest.permission.READ_CONTACTS)
        } else {
            vm.updatePrefs { it.copy(searchContacts = v) }
        }
    }
    if (prefs.searchContacts) {
        Cycle("tapping a contact", prefs.contactAction, ContactAction.entries) { v -> vm.updatePrefs { it.copy(contactAction = v) } }
        prefs.hiddenContacts.forEach { lk ->
            SettingRow("hidden: ${contactByKey[lk]?.name ?: lk}", "unhide", onClick = { vm.unhideContact(lk) })
        }
    }
    SettingRow("clear launch history", "reset", onClick = { confirmClearHistory = true })

    Section("gestures")
    Toggle("double-tap to lock", prefs.doubleTapLock) { v -> vm.updatePrefs { it.copy(doubleTapLock = v) } }
    SettingRow(
        "lock screen accessibility",
        if (LockService.isEnabled(context)) "[enabled]" else "[open ›]",
        onClick = { SystemActions.openAccessibilitySettings(context) },
    )
    SettingRow("swipe left", "${gestureSummary(prefs.swipeLeft)} ›", onClick = { pickingGesture = "LEFT" })
    SettingRow("swipe right", "${gestureSummary(prefs.swipeRight)} ›", onClick = { pickingGesture = "RIGHT" })

    if (prefs.hidden.isNotEmpty()) {
        Section("hidden apps")
        prefs.hidden.forEach { k ->
            SettingRow(appByKey[k]?.let(vm::appLabel) ?: k, "unhide", onClick = { vm.unhideApp(k) })
        }
    }

    Section("backup")
    SettingRow("export backup (.json)", "save", onClick = { exportDoc.launch("sysreadout-backup.json") })
    SettingRow("restore backup (.json)", "load", onClick = { importDoc.launch(arrayOf("application/json", "*/*")) })

    Section("about")
    LinkRow("sysreadout, version & licenses", "›") { vm.pushSettings(SettingsPage.About) }

    pickingGesture?.let { side ->
        AlertDialog(
            onDismissRequest = { pickingGesture = null },
            title = { Text(if (side == "LEFT") "swipe left" else "swipe right") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "nothing",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().clickable {
                            vm.updatePrefs { if (side == "LEFT") it.copy(swipeLeft = Gesture.None) else it.copy(swipeRight = Gesture.None) }
                            pickingGesture = null
                        }.padding(vertical = 8.dp),
                    )
                    Text(
                        "open an app…",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        color = SettingsColors.Accent,
                        modifier = Modifier.fillMaxWidth().clickable {
                            pickingAppFor = side
                            pickingGesture = null
                        }.padding(vertical = 8.dp),
                    )
                    GestureAction.entries.forEach { act ->
                        Text(
                            act.title,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().clickable {
                                val g = Gesture.Action(act)
                                vm.updatePrefs { if (side == "LEFT") it.copy(swipeLeft = g) else it.copy(swipeRight = g) }
                                pickingGesture = null
                            }.padding(vertical = 8.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingGesture = null }) { Text("cancel") } },
        )
    }

    pickingAppFor?.let { side ->
        AlertDialog(
            onDismissRequest = { pickingAppFor = null },
            title = { Text("pick app") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    apps.forEach { a ->
                        Text(
                            vm.appLabel(a),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().clickable {
                                val g = Gesture.App(a.key)
                                vm.updatePrefs { if (side == "LEFT") it.copy(swipeLeft = g) else it.copy(swipeRight = g) }
                                pickingAppFor = null
                            }.padding(vertical = 8.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingAppFor = null }) { Text("cancel") } },
        )
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("clear launch history?") },
            text = { Text("removes # frequent rankings until you launch apps again.") },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearHistory()
                    confirmClearHistory = false
                    vm.toast("history cleared")
                }) { Text("clear") }
            },
        )
    }

    pendingRestore?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("restore backup?") },
            text = { Text("replaces theme, presets, pinned apps, log rows, and custom fonts.") },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    vm.restoreBackupJson(json)
                    pendingRestore = null
                }) { Text("restore") }
            },
        )
    }
}

package com.asnidev.sysreadout.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.asnidev.sysreadout.LauncherViewModel
import com.asnidev.sysreadout.SettingsPage
import com.asnidev.sysreadout.SysReadoutApp
import com.asnidev.sysreadout.data.DEFAULT_BANNER
import com.asnidev.sysreadout.data.HAlign
import com.asnidev.sysreadout.data.LOG_INTERVALS
import com.asnidev.sysreadout.data.LauncherPrefs
import com.asnidev.sysreadout.data.LogLayout
import com.asnidev.sysreadout.data.MAX_MONITOR_ROWS
import com.asnidev.sysreadout.data.MONITOR_INTERVALS
import com.asnidev.sysreadout.data.MonitorPrefs
import com.asnidev.sysreadout.data.ProcSort
import com.asnidev.sysreadout.log.AccessKind
import com.asnidev.sysreadout.log.BannerText
import com.asnidev.sysreadout.log.ProbeCatalog
import com.asnidev.sysreadout.log.ProbeGroup
import com.asnidev.sysreadout.log.ProbeInfo
import com.asnidev.sysreadout.monitor.NotifListener
import com.asnidev.sysreadout.monitor.ShizukuState
import com.asnidev.sysreadout.system.SystemActions

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogPage(vm: LauncherViewModel, prefs: LauncherPrefs, monitor: MonitorPrefs) {
    val context = LocalContext.current
    val app = context.applicationContext as SysReadoutApp

    var editingBanner by remember { mutableStateOf(false) }
    var bannerDraft by remember { mutableStateOf(prefs.banner) }
    var pendingProbe by remember { mutableStateOf<ProbeInfo?>(null) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        pendingProbe?.let { p ->
            vm.toggleLogRow(p.id)
            pendingProbe = null
        }
        vm.sampleOnce()
    }

    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            vm.startDnsVpnConfirmed()
        } else {
            vm.toast("vpn permission denied")
        }
    }

    fun hasPerm(p: String): Boolean =
        ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    fun hasAccess(kind: AccessKind): Boolean = when (kind) {
        AccessKind.NONE -> true
        AccessKind.USAGE -> app.usageSource.hasAccess()
        AccessKind.SHIZUKU -> app.shizuku.state(monitor.shizuku) == ShizukuState.READY
        AccessKind.NOTIFICATIONS -> NotifListener.isEnabled(context)
        AccessKind.LOCATION -> hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)
        AccessKind.PHONE -> hasPerm(Manifest.permission.READ_PHONE_STATE)
        AccessKind.BLUETOOTH -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) hasPerm(Manifest.permission.BLUETOOTH_CONNECT) else true
        AccessKind.ACTIVITY -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) hasPerm(Manifest.permission.ACTIVITY_RECOGNITION) else true
    }

    fun requestProbeAccess(p: ProbeInfo) {
        when (p.needs) {
            AccessKind.LOCATION -> {
                val perms = buildList {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.NEARBY_WIFI_DEVICES)
                }.toTypedArray()
                permLauncher.launch(perms)
            }
            AccessKind.PHONE -> permLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE))
            AccessKind.BLUETOOTH -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
            AccessKind.ACTIVITY -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) permLauncher.launch(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION))
            AccessKind.USAGE -> {
                SystemActions.openUsageSettings(context)
                vm.toggleLogRow(p.id)
            }
            AccessKind.NOTIFICATIONS -> {
                SystemActions.openNotificationListenerSettings(context)
                vm.toggleLogRow(p.id)
            }
            AccessKind.SHIZUKU -> {
                vm.toggleLogRow(p.id)
                vm.pushSettings(SettingsPage.Shizuku)
            }
            AccessKind.NONE -> vm.toggleLogRow(p.id)
        }
    }

    val isClassic = prefs.logLayout == LogLayout.CLASSIC
    val shizukuState = app.shizuku.state(monitor.shizuku)
    val shownProbes = remember(prefs.logRows) { prefs.logRows.mapNotNull { ProbeCatalog.BY_ID[it] } }
    val shownSet = remember(prefs.logRows) { prefs.logRows.toSet() }

    Section("banner")
    Toggle("show banner", prefs.showBanner) { v -> vm.updatePrefs { it.copy(showBanner = v) } }
    if (prefs.showBanner) {
        LinkRow("edit text") {
            bannerDraft = prefs.banner
            editingBanner = true
        }
        Cycle("alignment", prefs.bannerAlign, HAlign.entries) { v ->
            vm.updatePrefs { it.copy(bannerAlign = v) }
        }
        Note(
            if (isClassic) "variables: " + BannerText.VARIABLES.joinToString(" ") { "{$it}" }
            else "banner shows in classic layout.",
        )
    }

    Section("layout")
    Cycle("log layout", prefs.logLayout, LogLayout.entries) { v ->
        vm.updatePrefs { it.copy(logLayout = v) }
    }
    if (!isClassic) {
        Cycle("new rows appear at", prefs.feedNewestAtTop, listOf(true, false), show = { if (it) "top" else "bottom" }) { v ->
            vm.updatePrefs { it.copy(feedNewestAtTop = v) }
        }
    }

    Section("pinned rows · shown")
    Note("tap to turn off · ↑ / ↓ reorders")
    if (shownProbes.isEmpty()) {
        Note("nothing shown — pick from below")
    } else {
        shownProbes.forEachIndexed { idx, p ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(modifier = Modifier.weight(1f).clickable { vm.toggleLogRow(p.id) }) {
                    Text("[x] ${p.id}", fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = SettingsColors.Text)
                    Text("    ${p.summary}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = SettingsColors.Muted)
                }
                Text(
                    "↑",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    color = if (idx > 0) SettingsColors.Accent else SettingsColors.Muted.copy(alpha = 0.3f),
                    modifier = Modifier.clickable(enabled = idx > 0) { vm.moveLogRow(p.id, -1) }.padding(8.dp),
                )
                Text(
                    "↓",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    color = if (idx < shownProbes.lastIndex) SettingsColors.Accent else SettingsColors.Muted.copy(alpha = 0.3f),
                    modifier = Modifier.clickable(enabled = idx < shownProbes.lastIndex) { vm.moveLogRow(p.id, 1) }.padding(8.dp),
                )
            }
        }
    }

    Section("pinned rows · available")
    ProbeGroup.entries.forEach { grp ->
        val items = ProbeCatalog.ALL.filter { it.group == grp && it.id !in shownSet }
        if (items.isNotEmpty()) {
            Text(
                "— ${grp.title}",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = SettingsColors.Muted,
                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
            )
            items.forEach { p ->
                val ok = hasAccess(p.needs)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (ok) vm.toggleLogRow(p.id)
                            else pendingProbe = p
                        }
                        .padding(vertical = 5.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("[ ]", fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = SettingsColors.Muted)
                        Text(p.id, fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = SettingsColors.Text)
                        if (p.needs != AccessKind.NONE) {
                            Text(
                                "· ${p.needs.tag}${if (!ok) " (needs access)" else ""}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = if (ok) SettingsColors.Accent else SettingsColors.Muted,
                            )
                        }
                    }
                    Text("    ${p.summary}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = SettingsColors.Muted)
                }
            }
        }
    }

    Section("sampling")
    Cycle("refresh interval", prefs.logIntervalSec, LOG_INTERVALS, show = { "${it}s" }) { v ->
        vm.updatePrefs { it.copy(logIntervalSec = v) }
    }

    Section("system monitor")
    SettingRow("usage access", if (app.usageSource.hasAccess()) "[granted]" else "[open ›]", onClick = {
        SystemActions.openUsageSettings(context)
    })
    SettingRow("notification access", if (NotifListener.isEnabled(context)) "[granted]" else "[open ›]", onClick = {
        SystemActions.openNotificationListenerSettings(context)
    })
    LinkRow("shizuku", "${shizukuState.name.lowercase().replace('_', ' ')} ›") {
        vm.pushSettings(SettingsPage.Shizuku)
    }
    Cycle("monitor refresh", monitor.intervalSec, MONITOR_INTERVALS, show = { "${it}s" }) { v ->
        vm.updateMonitor { it.copy(intervalSec = v) }
    }

    Section("monitor tables")
    Toggle("screen time", monitor.screenTime) { v -> vm.updateMonitor { it.copy(screenTime = v) } }
    if (monitor.screenTime) {
        Stepper(
            "screen time rows",
            monitor.screenRows.toString(),
            onMinus = { vm.updateMonitor { it.copy(screenRows = (it.screenRows - 1).coerceIn(1, MAX_MONITOR_ROWS)) } },
            onPlus = { vm.updateMonitor { it.copy(screenRows = (it.screenRows + 1).coerceIn(1, MAX_MONITOR_ROWS)) } },
        )
    }
    Toggle("traffic", monitor.traffic) { v -> vm.updateMonitor { it.copy(traffic = v) } }
    if (monitor.traffic) {
        Stepper(
            "traffic rows",
            monitor.trafficRows.toString(),
            onMinus = { vm.updateMonitor { it.copy(trafficRows = (it.trafficRows - 1).coerceIn(1, MAX_MONITOR_ROWS)) } },
            onPlus = { vm.updateMonitor { it.copy(trafficRows = (it.trafficRows + 1).coerceIn(1, MAX_MONITOR_ROWS)) } },
        )
    }
    Toggle("notifications today", monitor.notifTable) { v -> vm.updateMonitor { it.copy(notifTable = v) } }
    if (monitor.notifTable) {
        Stepper(
            "notification rows",
            monitor.notifRows.toString(),
            onMinus = { vm.updateMonitor { it.copy(notifRows = (it.notifRows - 1).coerceIn(1, MAX_MONITOR_ROWS)) } },
            onPlus = { vm.updateMonitor { it.copy(notifRows = (it.notifRows + 1).coerceIn(1, MAX_MONITOR_ROWS)) } },
        )
    }
    if (monitor.shizuku) {
        Toggle("processes (shizuku)", monitor.procs) { v -> vm.updateMonitor { it.copy(procs = v) } }
        if (monitor.procs) {
            Cycle("sort processes by", monitor.procSort, ProcSort.entries) { v -> vm.updateMonitor { it.copy(procSort = v) } }
            Stepper(
                "process rows",
                monitor.procRows.toString(),
                onMinus = { vm.updateMonitor { it.copy(procRows = (it.procRows - 1).coerceIn(1, MAX_MONITOR_ROWS)) } },
                onPlus = { vm.updateMonitor { it.copy(procRows = (it.procRows + 1).coerceIn(1, MAX_MONITOR_ROWS)) } },
            )
            Toggle("apps only", monitor.appsOnly) { v -> vm.updateMonitor { it.copy(appsOnly = v) } }
        }
        Toggle("connections (shizuku)", monitor.conns) { v -> vm.updateMonitor { it.copy(conns = v) } }
        Toggle("wakelocks (shizuku)", monitor.wakelocks) { v -> vm.updateMonitor { it.copy(wakelocks = v) } }
    }

    Section("monitor events")
    Toggle("app opened / closed", monitor.evApps) { v -> vm.updateMonitor { it.copy(evApps = v) } }
    Toggle("notifications", monitor.evNotif) { v -> vm.updateMonitor { it.copy(evNotif = v) } }
    if (monitor.evNotif) Toggle("show notification text", monitor.notifTitles) { v -> vm.updateMonitor { it.copy(notifTitles = v) } }
    Toggle("system events (battery)", monitor.evSystem) { v -> vm.updateMonitor { it.copy(evSystem = v) } }
    Toggle("dns queries (local vpn)", monitor.dnsVpn) { v ->
        if (v) {
            val prep = VpnService.prepare(context)
            if (prep != null) vpnLauncher.launch(prep)
            else vm.startDnsVpnConfirmed()
        } else {
            vm.stopDnsVpn()
        }
    }

    Section("stream")
    Toggle("show stream", prefs.showStream) { v -> vm.updatePrefs { it.copy(showStream = v) } }
    Toggle("timestamps", prefs.streamTimestamps) { v -> vm.updatePrefs { it.copy(streamTimestamps = v) } }

    if (editingBanner) {
        AlertDialog(
            onDismissRequest = { editingBanner = false },
            title = { Text("edit banner") },
            text = {
                Column {
                    OutlinedTextField(value = bannerDraft, onValueChange = { bannerDraft = it }, minLines = 3)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BannerText.VARIABLES.forEach { v ->
                            Text(
                                "{$v}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = SettingsColors.Accent,
                                modifier = Modifier.clickable { bannerDraft += "{$v}" }.padding(4.dp),
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { bannerDraft = DEFAULT_BANNER }) { Text("reset") }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.updatePrefs { it.copy(banner = bannerDraft) }
                    editingBanner = false
                }) { Text("save") }
            },
        )
    }

    pendingProbe?.let { p ->
        AlertDialog(
            onDismissRequest = { pendingProbe = null },
            title = { Text("${p.id} needs ${p.needs.tag}") },
            text = { Text("${p.summary}. Grant ${p.needs.tag} access now?") },
            dismissButton = { TextButton(onClick = { pendingProbe = null }) { Text("cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    requestProbeAccess(p)
                    if (p.needs == AccessKind.USAGE || p.needs == AccessKind.NOTIFICATIONS || p.needs == AccessKind.SHIZUKU) {
                        pendingProbe = null
                    }
                }) { Text("grant") }
            },
        )
    }
}

package com.asnidev.sysreadout.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import com.asnidev.sysreadout.LauncherViewModel
import com.asnidev.sysreadout.SysReadoutApp
import com.asnidev.sysreadout.data.MonitorPrefs
import com.asnidev.sysreadout.monitor.ShizukuState

@Composable
fun ShizukuPage(vm: LauncherViewModel, monitor: MonitorPrefs) {
    val context = LocalContext.current
    val app = context.applicationContext as SysReadoutApp
    var refreshTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(app.shizuku) {
        val listener = rikka.shizuku.Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            if (grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                app.shizuku.ensureBound(monitor.shizuku)
            }
            refreshTick++
        }
        app.shizuku.addPermissionListener(listener)
        onDispose { app.shizuku.removePermissionListener(listener) }
    }
    val state = remember(monitor.shizuku, refreshTick) { app.shizuku.state(monitor.shizuku) }
    var showSetup by remember { mutableStateOf(false) }

    Note("shizuku lets apps run read-only shell checks (ps, /proc, dumpsys) without root.")

    Section("bridge")
    Toggle("use shizuku", monitor.shizuku) { v -> vm.updateMonitor { it.copy(shizuku = v) } }
    SettingRow(
        label = "status",
        value = state.name.lowercase().replace('_', ' '),
        onClick = {
            when (state) {
                ShizukuState.NOT_INSTALLED -> runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                ShizukuState.NO_PERMISSION -> app.shizuku.requestPermission()
                ShizukuState.READY -> app.shizuku.ensureBound(true)
                else -> vm.toast("start shizuku via wireless debugging")
            }
        },
    )

    val step1 = app.shizuku.isInstalled()
    val step2 = step1 && state != ShizukuState.NOT_RUNNING
    val step3 = step2 && state != ShizukuState.NO_PERMISSION
    val step4 = state == ShizukuState.READY

    Section("checklist")
    listOf(
        Triple("1. shizuku installed", step1) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            Unit
        },
        Triple("2. shizuku running", step2) {
            val launch = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (launch != null) context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else vm.toast("open shizuku app to start service")
        },
        Triple("3. sysreadout allowed", step3) { app.shizuku.requestPermission() },
        Triple("4. connected", step4) { app.shizuku.ensureBound(true) },
    ).forEach { (label, ok, action) ->
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().clickable(onClick = action).padding(vertical = 8.dp),
        ) {
            Text(label, fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = if (ok) SettingsColors.Text else SettingsColors.Muted)
            Text(if (ok) "[ok]" else "[  ]", fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = if (ok) SettingsColors.Accent else SettingsColors.Muted)
        }
    }

    Section("one-tap access setup")
    SettingRow(
        label = "grant usage access via shizuku",
        value = if (state == ShizukuState.READY) "run ›" else "connect first",
        onClick = {
            if (state == ShizukuState.READY) showSetup = true
            else vm.toast("connect shizuku first")
        },
    )

    if (showSetup) {
        AlertDialog(
            onDismissRequest = { showSetup = false },
            title = { Text("shizuku one-tap access") },
            text = {
                Column {
                    SettingRow("grant PACKAGE_USAGE_STATS", "run", onClick = {
                        val ok = app.shizuku.grantAppPermission("GET_USAGE_STATS")
                        vm.toast(if (ok) "usage access granted" else "failed to grant")
                    })
                }
            },
            confirmButton = { TextButton(onClick = { showSetup = false }) { Text("done") } },
        )
    }
}

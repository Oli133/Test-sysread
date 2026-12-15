package com.asnidev.sysreadout.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.asnidev.sysreadout.BuildConfig
import com.asnidev.sysreadout.LauncherViewModel
import com.asnidev.sysreadout.SysReadoutApp
import com.asnidev.sysreadout.ui.Fonts

@Composable
fun AboutPage(vm: LauncherViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as SysReadoutApp
    var report by remember { mutableStateOf(app.crashGuard.readReport()) }
    var viewingCrash by remember { mutableStateOf(false) }
    var licenseModal by remember { mutableStateOf<Pair<String, String>?>(null) }

    Section("sysreadout")
    SettingRow("version", BuildConfig.VERSION_NAME, onClick = { vm.toast(BuildConfig.VERSION_NAME) })
    SettingRow("license", "GPL v3", onClick = { vm.toast("GNU General Public License v3") })
    SettingRow("source", "github.com/Oli133/SysReadout-Launcher ↗", onClick = {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Oli133/SysReadout-Launcher")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    })

    Section("diagnostics")
    if (report != null) {
        SettingRow("last crash", "view ›", onClick = { viewingCrash = true })
    } else {
        Note("no recorded crashes.")
    }

    Section("bundled fonts")
    Note("tap any font to view its license text.")
    Fonts.BUNDLED.filter { it.licenseFile != null }.forEach { font ->
        SettingRow(font.name, "${font.license} ›", onClick = {
            val text = runCatching {
                context.assets.open("licenses/${font.licenseFile}").bufferedReader().use { it.readText() }
            }.getOrDefault("License file unavailable.")
            licenseModal = font.name to text
        })
    }

    if (viewingCrash && report != null) {
        AlertDialog(
            onDismissRequest = { viewingCrash = false },
            title = { Text("last crash report") },
            text = {
                Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text(report!!, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    app.crashGuard.deleteReport()
                    report = null
                    viewingCrash = false
                }) { Text("delete") }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm.setPrimaryClip(ClipData.newPlainText("SysReadout Crash", report))
                    vm.toast("copied")
                    viewingCrash = false
                }) { Text("copy") }
            },
        )
    }

    licenseModal?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { licenseModal = null },
            title = { Text(title) },
            text = {
                Column(modifier = Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    Text(body, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { licenseModal = null }) { Text("close") } },
        )
    }
}

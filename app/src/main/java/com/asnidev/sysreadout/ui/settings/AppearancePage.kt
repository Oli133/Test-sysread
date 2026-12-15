package com.asnidev.sysreadout.ui.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asnidev.sysreadout.data.BUILT_IN_PRESETS
import com.asnidev.sysreadout.data.PREFIX_CHOICES
import com.asnidev.sysreadout.data.Preset
import com.asnidev.sysreadout.data.StyleElement
import com.asnidev.sysreadout.data.applyTo
import com.asnidev.sysreadout.data.specFor
import com.asnidev.sysreadout.ui.Fonts
import com.asnidev.sysreadout.LauncherViewModel
import com.asnidev.sysreadout.SettingsPage

private enum class EditingColor { BG, ACCENT, BACKING }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppearancePage(vm: LauncherViewModel, prefs: com.asnidev.sysreadout.data.LauncherPrefs, theme: com.asnidev.sysreadout.data.Theme, userPresets: List<Preset>, customFonts: List<com.asnidev.sysreadout.data.CustomFontInfo>) {
    var editingColor by remember { mutableStateOf<EditingColor?>(null) }
    var savingPreset by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    val prefixChoices = remember(theme.prefix) {
        if (theme.prefix in PREFIX_CHOICES) PREFIX_CHOICES else PREFIX_CHOICES + theme.prefix
    }

    @Composable
    fun PresetRow(preset: Preset, isUser: Boolean) {
        val t = preset.theme
        val active = t == theme
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { vm.updateTheme { preset.theme } },
                    onLongClick = if (isUser) { { vm.deletePreset(preset.name) } } else null,
                )
                .padding(vertical = 4.dp),
        ) {
            Text(
                text = if (active) "* " else "  ",
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                color = SettingsColors.Accent,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(Color(t.background))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = t.prefix.replace("{n}", "1") + t.menu.case.applyTo(preset.name),
                    fontFamily = Fonts.familyFor(t.menu.font, customFonts),
                    fontSize = minOf(20f, t.menu.size).sp,
                    fontWeight = if (t.menu.bold) FontWeight.Bold else FontWeight.Normal,
                    color = Color(t.menu.color),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .background(Color(t.accent))
                    .border(1.dp, SettingsColors.Muted.copy(alpha = 0.4f)),
            )
        }
    }

    Section("presets")
    Note("tap to apply. long-press your own presets to delete.")
    BUILT_IN_PRESETS.forEach { PresetRow(it, false) }
    userPresets.forEach { PresetRow(it, true) }
    LinkRow("save current as preset…", "+") {
        presetName = ""
        savingPreset = true
    }

    Section("screen")
    Toggle("oled black", prefs.oled) { v -> vm.updatePrefs { it.copy(oled = v) } }
    Note("pure black background with any theme or preset.")
    LinkRow("crt effects", if (theme.crt.isOff) "off ›" else "on ›") {
        vm.pushSettings(SettingsPage.Crt)
    }

    Section("colours")
    ColorRow("background", theme.background) { editingColor = EditingColor.BG }
    if (prefs.oled) Note("oled black is on: background renders as black until turned off.")
    ColorRow("accent", theme.accent) { editingColor = EditingColor.ACCENT }
    ColorRow("backing", theme.backing) { editingColor = EditingColor.BACKING }

    Section("text")
    StyleElement.entries.forEach { el ->
        val spec = theme.specFor(el)
        val sz = if (spec.size % 1f == 0f) spec.size.toInt().toString() else "%.1f".format(spec.size)
        LinkRow(el.title, "${Fonts.nameFor(spec.font, customFonts)} · ${sz}sp ›") {
            vm.pushSettings(SettingsPage.Element(el))
        }
    }

    Section("menu entries")
    Cycle(
        label = "prefix",
        value = theme.prefix,
        options = prefixChoices,
        show = { if (it.isEmpty()) "none" else "\"${it.replace("{n}", "1")}\"" },
    ) { v -> vm.updateTheme { it.copy(prefix = v) } }

    editingColor?.let { which ->
        val init = when (which) {
            EditingColor.BG -> theme.background
            EditingColor.ACCENT -> theme.accent
            EditingColor.BACKING -> theme.backing
        }
        ColorDialog(
            title = which.name.lowercase(),
            initial = init,
            onDismiss = { editingColor = null },
            onPick = { c ->
                vm.updateTheme {
                    when (which) {
                        EditingColor.BG -> it.copy(background = c)
                        EditingColor.ACCENT -> it.copy(accent = c)
                        EditingColor.BACKING -> it.copy(backing = c)
                    }
                }
                editingColor = null
            },
        )
    }

    if (savingPreset) {
        AlertDialog(
            onDismissRequest = { savingPreset = false },
            title = { Text("preset name") },
            text = {
                OutlinedTextField(value = presetName, onValueChange = { presetName = it }, singleLine = true)
            },
            dismissButton = { TextButton(onClick = { savingPreset = false }) { Text("cancel") } },
            confirmButton = {
                TextButton(enabled = presetName.trim().isNotEmpty(), onClick = {
                    vm.savePreset(presetName)
                    savingPreset = false
                }) { Text("save") }
            },
        )
    }
}

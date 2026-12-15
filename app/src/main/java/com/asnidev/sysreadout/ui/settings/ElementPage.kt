package com.asnidev.sysreadout.ui.settings

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asnidev.sysreadout.LauncherViewModel
import com.asnidev.sysreadout.data.CustomFontInfo
import com.asnidev.sysreadout.data.StyleElement
import com.asnidev.sysreadout.data.TextCase
import com.asnidev.sysreadout.data.Theme
import com.asnidev.sysreadout.data.specFor
import com.asnidev.sysreadout.data.withSpec
import com.asnidev.sysreadout.ui.Fonts
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ElementPage(
    vm: LauncherViewModel,
    element: StyleElement,
    theme: Theme,
    customFonts: List<CustomFontInfo>,
) {
    val context = LocalContext.current
    val spec = theme.specFor(element)
    var editingColor by remember { mutableStateOf(false) }

    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            var name = "custom.ttf"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: name
            }
            vm.importFont(uri, name, element)
        }
    }

    fun update(fn: (com.asnidev.sysreadout.data.TextSpec) -> com.asnidev.sysreadout.data.TextSpec) {
        vm.updateTheme { it.withSpec(element, fn(it.specFor(element)).clamped()) }
    }

    Section("size & style")
    Stepper(
        label = "size",
        value = "${spec.size.roundToInt()}sp",
        onMinus = { update { it.copy(size = it.size - if (element == StyleElement.CLOCK) 2f else 1f) } },
        onPlus = { update { it.copy(size = it.size + if (element == StyleElement.CLOCK) 2f else 1f) } },
    )
    Toggle("bold", spec.bold) { v -> update { it.copy(bold = v) } }
    Cycle("case", spec.case, TextCase.entries, show = { it.name.lowercase().replace('_', ' ') }) { v ->
        update { it.copy(case = v) }
    }
    SliderRow(
        label = "letter spacing",
        value = spec.spacing,
        range = -0.05f..0.25f,
        formatValue = { "%.2f".format(it) },
    ) { v -> update { it.copy(spacing = v) } }
    ColorRow("color", spec.color) { editingColor = true }

    Section("font")
    Fonts.BUNDLED.forEach { font ->
        val selected = spec.font == font.id
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = { update { it.copy(font = font.id) } })
                .padding(vertical = 8.dp),
        ) {
            Text(
                text = font.name,
                fontFamily = font.family,
                fontSize = 15.sp,
                color = if (selected) SettingsColors.Accent else SettingsColors.Text,
            )
            Text(
                text = if (selected) "*" else "",
                fontFamily = font.family,
                fontSize = 15.sp,
                color = SettingsColors.Accent,
            )
        }
    }

    if (customFonts.isNotEmpty()) {
        Section("imported fonts")
        Note("long-press to delete.")
        customFonts.forEach { font ->
            val selected = spec.font == font.id
            SettingRow(
                label = font.name,
                value = if (selected) "*" else "",
                onClick = { update { it.copy(font = font.id) } },
                onLongClick = { vm.deleteCustomFont(font.id) },
            )
        }
    }

    LinkRow("import .ttf / .otf font…", "+") {
        fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "*/*"))
    }

    if (editingColor) {
        ColorDialog(
            title = "${element.title} color",
            initial = spec.color,
            onDismiss = { editingColor = false },
            onPick = { c ->
                update { it.copy(color = c) }
                editingColor = false
            },
        )
    }
}

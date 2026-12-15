package com.asnidev.sysreadout.ui.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asnidev.sysreadout.data.formatColorHex
import com.asnidev.sysreadout.data.parseColorHex

object SettingsColors {
    val Bg = Color(0xFF050807)
    val Card = Color(0xFF0C120F)
    val Text = Color(0xFFE8ECE9)
    val Accent = Color(0xFF3DDC84)
    val Muted = Color(0xFF8A938D)
}

@Composable
fun Section(title: String) {
    Text(
        text = "# $title",
        fontFamily = FontFamily.Monospace,
        fontSize = 14.sp,
        color = SettingsColors.Accent,
        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp),
    )
}

@Composable
fun Note(text: String) {
    Text(
        text = text,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        color = SettingsColors.Muted,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 9.dp),
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            color = SettingsColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            color = SettingsColors.Accent,
            maxLines = 1,
        )
    }
}

@Composable
fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(
        label = label,
        value = if (value) "[x]" else "[ ]",
        onClick = { onChange(!value) },
    )
}

@Composable
fun <T> Cycle(
    label: String,
    value: T,
    options: List<T>,
    show: (T) -> String = { it.toString().lowercase() },
    onChange: (T) -> Unit,
) {
    SettingRow(
        label = label,
        value = show(value),
        onClick = {
            val idx = options.indexOf(value)
            onChange(options[(idx + 1) % options.size])
        },
    )
}

@Composable
fun LinkRow(label: String, value: String = "›", onClick: () -> Unit) {
    SettingRow(label = label, value = value, onClick = onClick)
}

@Composable
fun Stepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            color = SettingsColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            color = SettingsColors.Accent,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(
            text = "[−]",
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            color = SettingsColors.Text,
            modifier = Modifier.clickable(onClick = onMinus).padding(horizontal = 8.dp, vertical = 6.dp),
        )
        Text(
            text = "[+]",
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            color = SettingsColors.Text,
            modifier = Modifier.clickable(onClick = onPlus).padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    formatValue: (Float) -> String = { "${(it * 100).toInt()}%" },
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = SettingsColors.Text)
            Text(formatValue(value), fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = SettingsColors.Accent)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = SettingsColors.Accent,
                activeTrackColor = SettingsColors.Accent,
                inactiveTrackColor = SettingsColors.Muted.copy(alpha = 0.3f),
            ),
        )
    }
}

@Composable
fun ColorRow(label: String, color: Long, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 9.dp),
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            color = SettingsColors.Text,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(18.dp)
                .background(Color(color))
                .border(1.dp, SettingsColors.Muted.copy(alpha = 0.5f)),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = formatColorHex(color),
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            color = SettingsColors.Accent,
        )
    }
}

@Composable
fun SettingsHeader(
    path: List<String>,
    onBack: (() -> Unit)?,
    onClose: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
    ) {
        Column(modifier = Modifier.weight(1f).clickable { (onBack ?: onClose)() }) {
            Text(
                text = "sysreadout --config" + path.joinToString("") { " › $it" },
                fontFamily = FontFamily.Monospace,
                fontSize = 17.sp,
                color = SettingsColors.Accent,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (onBack != null) "tap here or press back to go up" else "tap here or press back to go home",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = SettingsColors.Muted,
            )
        }
        Text(
            text = "[home]",
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = SettingsColors.Muted,
            modifier = Modifier.clickable(onClick = onClose).padding(4.dp),
        )
    }
}

private val SWATCHES = listOf(
    0xFF1AFF80L, 0xFF33FF33L, 0xFF3DDC84L, 0xFF12B85CL, 0xFFB4FF39L, 0xFF00F0FFL,
    0xFFFFB000L, 0xFFFFCC00L, 0xFFFF5555L, 0xFFFF3EA5L, 0xFF7A5CFFL, 0xFF5C9DFFL,
    0xFFFFFFFFL, 0xFFE8ECE9L, 0xFFE8F0FFL, 0xFF8A938DL, 0xFF4A4A4AL, 0xFF1E1E1EL,
    0xFF000000L, 0xFF050807L, 0xFF020E05L, 0xFF0E0800L, 0xFF0A0C10L, 0xFF0B0221L,
)

@Composable
fun ColorDialog(
    title: String,
    initial: Long,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
) {
    var hex by remember { mutableStateOf(formatColorHex(initial)) }
    val parsed = parseColorHex(hex)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontFamily = FontFamily.Monospace) },
        text = {
            Column {
                SWATCHES.chunked(6).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        row.forEach { c ->
                            val selected = c == parsed
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(Color(c))
                                    .border(if (selected) 2.dp else 1.dp, if (selected) SettingsColors.Text else SettingsColors.Muted.copy(alpha = 0.5f))
                                    .clickable { hex = formatColorHex(c) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = hex,
                    onValueChange = { hex = it },
                    label = { Text("#RRGGBB or #AARRGGBB") },
                    isError = parsed == null,
                    singleLine = true,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("cancel") }
        },
        confirmButton = {
            TextButton(enabled = parsed != null, onClick = { parsed?.let(onPick) }) { Text("ok") }
        },
    )
}

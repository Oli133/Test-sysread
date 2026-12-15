package com.asnidev.sysreadout.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.asnidev.sysreadout.apps.AppEntry
import com.asnidev.sysreadout.apps.AppRepository
import com.asnidev.sysreadout.data.CustomFontInfo
import com.asnidev.sysreadout.data.Gesture
import com.asnidev.sysreadout.data.HAlign
import com.asnidev.sysreadout.data.LauncherPrefs
import com.asnidev.sysreadout.data.Theme
import com.asnidev.sysreadout.data.VAlign
import com.asnidev.sysreadout.system.SystemActions
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    prefs: LauncherPrefs,
    theme: Theme,
    customFonts: List<CustomFontInfo>,
    apps: List<AppEntry>,
    safeMode: Boolean,
    menuCapacity: Int,
    appLabel: (AppEntry) -> String,
    onMenuCapacity: (Int) -> Unit,
    onLaunchApp: (AppEntry) -> Unit,
    onMovePinned: (String, Int) -> Unit,
    onUnpin: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onAppInfo: (AppEntry) -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    onDoubleTap: () -> Unit,
    onLongPressEmpty: () -> Unit,
    onLeaveSafeMode: () -> Unit,
) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            val msToMin = 60_000L - (now.time % 60_000L)
            delay(msToMin.coerceAtLeast(250L))
        }
    }

    val crt = theme.crt
    val homeGlow = if (crt.menuToo) crt.glow else 0f
    val homeFringe = if (crt.menuToo) crt.fringe else 0f
    val clockStyle = buildTextStyle(theme.clock, customFonts, homeGlow, homeFringe)
    val dateStyle = buildTextStyle(theme.date, customFonts, homeGlow, homeFringe)
    val menuStyle = buildTextStyle(theme.menu, customFonts, homeGlow, homeFringe)

    val byKey = remember(apps) { apps.associateBy { it.key } }
    val pinnedApps = remember(prefs.pinned, byKey) { prefs.pinned.mapNotNull { byKey[it] } }

    var menuTarget by remember { mutableStateOf<AppEntry?>(null) }
    var renamingApp by remember { mutableStateOf<AppEntry?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val hAlign = when (prefs.hAlign) {
        HAlign.START -> Alignment.Start
        HAlign.CENTER -> Alignment.CenterHorizontally
        HAlign.END -> Alignment.End
    }
    val vArrange = when (prefs.vAlign) {
        VAlign.TOP -> Arrangement.Top
        VAlign.CENTER -> Arrangement.Center
        VAlign.BOTTOM -> Arrangement.Bottom
    }

    val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
    val dateText = SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now)

    Column(
        horizontalAlignment = hAlign,
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .pointerInput(prefs.doubleTapLock) {
                detectTapGestures(
                    onDoubleTap = { if (prefs.doubleTapLock) onDoubleTap() },
                    onLongPress = { onLongPressEmpty() },
                )
            }
            .pointerInput(Unit) {
                var dragX = 0f
                var dragY = 0f
                detectDragGestures(
                    onDragStart = { dragX = 0f; dragY = 0f },
                    onDrag = { _, dragAmount ->
                        dragX += dragAmount.x
                        dragY += dragAmount.y
                    },
                    onDragEnd = {
                        val threshold = 110f
                        if (abs(dragY) > abs(dragX) && abs(dragY) > threshold) {
                            if (dragY < 0f) onSwipeUp() else onSwipeDown()
                        } else if (abs(dragX) > abs(dragY) && abs(dragX) > threshold) {
                            if (dragX < 0f) onSwipeLeft() else onSwipeRight()
                        }
                    },
                )
            },
    ) {
        if (safeMode) {
            Text(
                text = formatElementText(theme.date, "safe mode after crashes · tap to resume"),
                style = dateStyle.copy(color = inkColorFor(prefs.entryStyle, theme, theme.date.color)),
                modifier = Modifier
                    .clip(RoundedCornerShape(2.dp))
                    .background(backingColorFor(prefs.entryStyle, theme, theme.date.color))
                    .combinedClickable(onClick = onLeaveSafeMode)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = vArrange,
            horizontalAlignment = hAlign,
        ) {
            if (prefs.showClock) {
                Text(
                    text = formatElementText(theme.clock, timeText),
                    style = clockStyle.copy(color = inkColorFor(prefs.entryStyle, theme, theme.clock.color)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .background(backingColorFor(prefs.entryStyle, theme, theme.clock.color))
                        .combinedClickable(
                            onClick = { SystemActions.openAlarms(context) },
                            onLongClick = onLongPressEmpty,
                        )
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }
            if (prefs.showDate) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = formatElementText(theme.date, dateText),
                    style = dateStyle.copy(color = inkColorFor(prefs.entryStyle, theme, theme.date.color)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .background(backingColorFor(prefs.entryStyle, theme, theme.date.color))
                        .combinedClickable(
                            onClick = { SystemActions.openCalendar(context) },
                            onLongClick = onLongPressEmpty,
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            Spacer(Modifier.height(18.dp))

            BoxWithConstraints(modifier = Modifier.weight(1f, fill = false).fillMaxWidth()) {
                val density = LocalDensity.current
                val rowHeightPx = with(density) { (theme.menu.size * 1.25f + 14f).dp.toPx() }
                val cap = (constraints.maxHeight / rowHeightPx.coerceAtLeast(24f)).toInt().coerceAtLeast(1)
                LaunchedEffect(cap) { onMenuCapacity(cap) }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = hAlign,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (pinnedApps.isEmpty()) {
                        Text(
                            text = formatElementText(theme.date, "swipe up for apps · long-press one to pin it"),
                            style = dateStyle.copy(color = inkColorFor(prefs.entryStyle, theme, theme.date.color)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(2.dp))
                                .background(backingColorFor(prefs.entryStyle, theme, theme.date.color))
                                .combinedClickable(onClick = onSwipeUp, onLongClick = onLongPressEmpty)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    } else {
                        pinnedApps.take(menuCapacity).forEachIndexed { idx, app ->
                            val prefix = theme.prefix.replace("{n}", (idx + 1).toString())
                            Box {
                                EntryChip(
                                    text = prefix + formatElementText(theme.menu, appLabel(app)),
                                    entryStyle = prefs.entryStyle,
                                    theme = theme,
                                    textStyle = menuStyle,
                                    onClick = { onLaunchApp(app) },
                                    onLongClick = { menuTarget = app },
                                )
                                DropdownMenu(
                                    expanded = menuTarget?.key == app.key,
                                    onDismissRequest = { menuTarget = null },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("rename") },
                                        onClick = {
                                            renamingApp = app
                                            renameDraft = appLabel(app)
                                            menuTarget = null
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("move up") },
                                        onClick = {
                                            onMovePinned(app.key, -1)
                                            menuTarget = null
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("move down") },
                                        onClick = {
                                            onMovePinned(app.key, 1)
                                            menuTarget = null
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("remove from home") },
                                        onClick = {
                                            onUnpin(app.key)
                                            menuTarget = null
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("app info") },
                                        onClick = {
                                            onAppInfo(app)
                                            menuTarget = null
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renamingApp?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingApp = null },
            title = { Text("rename") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    placeholder = { Text(target.label) },
                    singleLine = true,
                )
            },
            dismissButton = {
                TextButton(onClick = {
                    onRename(target.key, "")
                    renamingApp = null
                }) { Text("reset") }
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(target.key, renameDraft)
                    renamingApp = null
                }) { Text("ok") }
            },
        )
    }
}

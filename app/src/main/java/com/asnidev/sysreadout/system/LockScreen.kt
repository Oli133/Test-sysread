package com.asnidev.sysreadout.system

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asnidev.sysreadout.data.CustomFontInfo
import com.asnidev.sysreadout.data.LauncherPrefs
import com.asnidev.sysreadout.data.LockMode
import com.asnidev.sysreadout.data.Theme
import com.asnidev.sysreadout.log.BannerContext
import com.asnidev.sysreadout.log.BannerText
import com.asnidev.sysreadout.log.LogFrame
import com.asnidev.sysreadout.ui.CrtLayer
import com.asnidev.sysreadout.ui.LogBackdrop
import com.asnidev.sysreadout.ui.buildTextStyle
import com.asnidev.sysreadout.ui.formatElementText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SAFE_SNAPSHOT_ROWS = setOf(
    "time", "moon", "self", "cpu", "cores", "load", "mem", "vm", "swap",
    "therm", "temps", "bat", "pwr", "fs", "sd", "disp", "compass",
)

fun filterSnapshotFrame(
    full: LogFrame,
    prefs: LauncherPrefs,
    bannerCtx: BannerContext,
): LogFrame {
    if (!prefs.snapshotPrivate) return full
    val pinned = full.pinned.filter { line ->
        val key = line.substringBefore(' ').trim()
        key in SAFE_SNAPSHOT_ROWS
    }
    val banner = if (prefs.showBanner) BannerText.render(prefs.banner, bannerCtx, safeOnly = true) else emptyList()
    return LogFrame(banner = banner, pinned = pinned)
}

@Composable
fun LockScreenOverlay(
    prefs: LauncherPrefs,
    theme: Theme,
    customFonts: List<CustomFontInfo>,
    frame: LogFrame,
    bannerCtx: BannerContext,
    lockImagePath: String?,
    onUnlock: () -> Unit,
) {
    BackHandler { onUnlock() }

    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay((60_000L - (now.time % 60_000L)).coerceAtLeast(250L))
        }
    }

    val wallpaperBitmap by produceState<ImageBitmap?>(initialValue = null, lockImagePath, prefs.lockMode) {
        value = if (prefs.lockMode == LockMode.IMAGE && !lockImagePath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(lockImagePath)
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() else null
                }.getOrNull()
            }
        } else null
    }

    val snapshotFrame = remember(frame, prefs, bannerCtx) {
        filterSnapshotFrame(frame, prefs, bannerCtx)
    }

    val crt = theme.crt
    val clockStyle = buildTextStyle(theme.clock, customFonts, if (crt.menuToo) crt.glow else 0f)
    val dateStyle = buildTextStyle(theme.date, customFonts, if (crt.menuToo) crt.glow else 0f)

    CrtLayer(crt = crt) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(theme.background))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onUnlock,
                )
                .pointerInput(Unit) {
                    var dragUp = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragUp = 0f },
                        onVerticalDrag = { _, d -> dragUp += d },
                        onDragEnd = { if (dragUp < -90f) onUnlock(); dragUp = 0f },
                    )
                },
        ) {
            if (prefs.lockMode == LockMode.IMAGE && wallpaperBitmap != null) {
                Image(
                    bitmap = wallpaperBitmap!!,
                    contentDescription = "Lock screen wallpaper",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
            } else if (prefs.lockMode == LockMode.SNAPSHOT) {
                LogBackdrop(
                    prefs = prefs,
                    theme = theme,
                    customFonts = customFonts,
                    frame = snapshotFrame,
                    safeMode = false,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxSize().systemBarsPadding().padding(vertical = 48.dp, horizontal = 24.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatElementText(theme.clock, SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)),
                        style = clockStyle,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = formatElementText(theme.date, SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now)),
                        style = dateStyle,
                    )
                }
                Text(
                    text = "swipe up or tap to unlock",
                    style = dateStyle.copy(fontSize = 11.sp, color = Color(theme.date.color).copy(alpha = 0.7f)),
                )
            }
        }
    }
}

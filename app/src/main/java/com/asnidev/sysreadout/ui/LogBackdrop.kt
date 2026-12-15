package com.asnidev.sysreadout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asnidev.sysreadout.data.CustomFontInfo
import com.asnidev.sysreadout.data.HAlign
import com.asnidev.sysreadout.data.LauncherPrefs
import com.asnidev.sysreadout.data.LogLayout
import com.asnidev.sysreadout.data.Theme
import com.asnidev.sysreadout.log.LogFrame
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SAFE_MODE_LINES = listOf(
    "safe  sysreadout crashed twice right after starting,",
    "      so it started in safe mode: the log, the system",
    "      monitor, shizuku, the dns monitor and your look",
    "      are paused. tap \"resume\" on the home screen to",
    "      switch them back on. the crash report is in",
    "      settings › about.",
)

private fun formatStamp(ms: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms))

@Composable
fun LogBackdrop(
    prefs: LauncherPrefs,
    theme: Theme,
    customFonts: List<CustomFontInfo>,
    frame: LogFrame,
    safeMode: Boolean,
    modifier: Modifier = Modifier,
    onFeedCapacity: (Int) -> Unit = {},
) {
    val crt = theme.crt
    val logStyle = buildTextStyle(theme.log, customFonts, crt.glow, crt.fringe, lineHeightMultiplier = 1.25f)
    val dimStyle = logStyle.copy(color = Color(theme.log.color).copy(alpha = 0.55f))
    val oldStreamStyle = logStyle.copy(color = Color(theme.log.color).copy(alpha = 0.60f))
    val bannerStyle = buildTextStyle(theme.banner, customFonts, crt.glow, crt.fringe, lineHeightMultiplier = 1.25f)

    val padH = (12f + 24f * crt.curvature).dp
    val padV = (8f + 40f * crt.curvature).dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = padH, vertical = padV),
    ) {
        if (safeMode) {
            Column(modifier = Modifier.fillMaxSize()) {
                SAFE_MODE_LINES.forEach { line ->
                    Text(
                        text = formatElementText(theme.log, line),
                        style = logStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
            return@Box
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (frame.banner.isNotEmpty() && prefs.logLayout == LogLayout.CLASSIC) {
                val align = when (prefs.bannerAlign) {
                    HAlign.START -> TextAlign.Start
                    HAlign.CENTER -> TextAlign.Center
                    HAlign.END -> TextAlign.End
                }
                frame.banner.forEach { line ->
                    Text(
                        text = formatElementText(theme.banner, line),
                        style = bannerStyle,
                        textAlign = align,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            if (prefs.logLayout == LogLayout.FEED) {
                LaunchedEffect(Unit) { onFeedCapacity(42) }
                val rows = if (prefs.feedNewestAtTop) frame.feed else frame.feed.reversed()
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = if (prefs.feedNewestAtTop) Arrangement.Top else Arrangement.Bottom,
                ) {
                    rows.forEach { item ->
                        val text = if (prefs.streamTimestamps && item.time != null) {
                            "${formatStamp(item.time)} ${item.text}"
                        } else item.text
                        Text(
                            text = formatElementText(theme.log, text),
                            style = logStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
            } else {
                frame.pinned.forEach { row ->
                    Text(
                        text = formatElementText(theme.log, row),
                        style = logStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }

                frame.tables.forEach { table ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formatElementText(theme.log, "── ${table.title} ${"─".repeat(48)}"),
                        style = dimStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                    if (table.header.isNotBlank()) {
                        Text(
                            text = formatElementText(theme.log, table.header),
                            style = dimStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                    table.rows.forEach { r ->
                        Text(
                            text = formatElementText(theme.log, r),
                            style = logStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }

                if (prefs.showStream) {
                    if (frame.pinned.isNotEmpty() || frame.tables.isNotEmpty()) {
                        Text(
                            text = "─".repeat(72),
                            style = dimStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        frame.stream.forEachIndexed { idx, line ->
                            val isNewest = idx == frame.stream.lastIndex
                            val text = if (prefs.streamTimestamps) "${formatStamp(line.time)} ${line.text}" else line.text
                            Text(
                                text = formatElementText(theme.log, text),
                                style = if (isNewest) logStyle else oldStreamStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }
    }
}

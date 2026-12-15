package com.asnidev.sysreadout.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asnidev.sysreadout.data.EntryStyle
import com.asnidev.sysreadout.data.Theme

fun backingColorFor(style: EntryStyle, theme: Theme, inkColor: Long): Color = when (style) {
    EntryStyle.FROSTED -> Color(theme.backing).copy(alpha = 0.50f)
    EntryStyle.HIGHLIGHT -> Color(theme.backing).copy(alpha = 0.88f)
    EntryStyle.INVERTED -> Color(inkColor)
    EntryStyle.BARE -> Color.Transparent
}

fun inkColorFor(style: EntryStyle, theme: Theme, inkColor: Long): Color =
    if (style == EntryStyle.INVERTED) Color(theme.background) else Color(inkColor)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryChip(
    text: String,
    entryStyle: EntryStyle,
    theme: Theme,
    textStyle: TextStyle,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = backingColorFor(entryStyle, theme, theme.menu.color)
    val ink = inkColorFor(entryStyle, theme, theme.menu.color)
    Text(
        text = text,
        style = textStyle.copy(color = ink),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

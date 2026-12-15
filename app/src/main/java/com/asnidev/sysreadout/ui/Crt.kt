package com.asnidev.sysreadout.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asnidev.sysreadout.data.CrtConfig
import com.asnidev.sysreadout.data.CustomFontInfo
import com.asnidev.sysreadout.data.TextSpec
import com.asnidev.sysreadout.data.applyTo
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random

fun buildTextStyle(
    spec: TextSpec,
    customFonts: List<CustomFontInfo>,
    glow: Float = 0f,
    fringe: Float = 0f,
    lineHeightMultiplier: Float? = null,
    overrideColor: Color? = null,
): TextStyle {
    val color = overrideColor ?: Color(spec.color)
    val shadow = when {
        glow > 0f -> Shadow(
            color = color.copy(alpha = (0.5f + 0.4f * glow).coerceIn(0f, 1f)),
            offset = Offset.Zero,
            blurRadius = (spec.size * 0.6f * glow).coerceAtLeast(3f),
        )
        fringe > 0f -> Shadow(
            color = Color(0x73FF3232),
            offset = Offset(fringe * 3f, 0f),
            blurRadius = 1f,
        )
        else -> null
    }
    return TextStyle(
        fontFamily = Fonts.familyFor(spec.font, customFonts),
        fontSize = spec.size.sp,
        fontWeight = if (spec.bold) FontWeight.Bold else FontWeight.Normal,
        letterSpacing = spec.spacing.sp * 6f,
        color = color,
        lineHeight = lineHeightMultiplier?.let { (spec.size * it).sp } ?: TextStyle.Default.lineHeight,
        shadow = shadow,
    )
}

fun formatElementText(spec: TextSpec, raw: String): String = spec.case.applyTo(raw)

@Composable
fun CrtLayer(
    crt: CrtConfig,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (crt.isOff) {
        Box(modifier = modifier.fillMaxSize(), content = content)
        return
    }

    var flickerAlpha by remember { mutableFloatStateOf(1f) }
    var grainTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(crt.flicker, crt.grain) {
        if (crt.flicker <= 0f && crt.grain <= 0f) {
            flickerAlpha = 1f
            return@LaunchedEffect
        }
        var phase = 0f
        while (true) {
            phase += 0.05f
            if (crt.flicker > 0f) {
                flickerAlpha = 1f - crt.flicker * 0.08f * (0.5f + 0.5f * sin(phase * 47f))
            }
            if (crt.grain > 0f) grainTick++
            delay(50L)
        }
    }

    val radius = (crt.curvature * 28f).dp
    val scale = if (crt.curvature > 0f) 1f - crt.curvature * 0.015f else 1f
    val shape = RoundedCornerShape(radius)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = flickerAlpha
            }
            .clip(shape)
            .drawWithContent {
                drawContent()
                if (crt.scanlines > 0f) {
                    val alpha = 0.42f * crt.scanlines
                    val step = 4f
                    var y = 0f
                    while (y < size.height) {
                        drawRect(
                            color = Color.Black.copy(alpha = alpha),
                            topLeft = Offset(0f, y),
                            size = Size(size.width, 1.5f),
                        )
                        y += step
                    }
                }
                if (crt.vignette > 0f) {
                    drawRect(
                        brush = Brush.radialGradient(
                            0.45f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.78f * crt.vignette),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = maxOf(size.width, size.height) * 0.65f,
                        ),
                    )
                }
                if (crt.fringe > 0f) {
                    val fAlpha = 0.14f * crt.fringe
                    drawRect(color = Color(0xFFFF2244).copy(alpha = fAlpha), size = Size(4f, size.height))
                    drawRect(
                        color = Color(0xFF2288FF).copy(alpha = fAlpha),
                        topLeft = Offset(size.width - 4f, 0f),
                        size = Size(4f, size.height),
                    )
                }
            }
            .then(
                if (crt.curvature > 0f) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.08f * crt.curvature), shape)
                } else Modifier,
            ),
    ) {
        content()
        if (crt.grain > 0f) {
            val rnd = remember(grainTick) { Random(grainTick) }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.35f * crt.grain),
            ) {
                val specks = 180
                repeat(specks) {
                    val x = rnd.nextFloat() * size.width
                    val y = rnd.nextFloat() * size.height
                    val w = rnd.nextFloat() * 3f + 1f
                    drawRect(
                        color = if (rnd.nextBoolean()) Color.White else Color.Black,
                        topLeft = Offset(x, y),
                        size = Size(w, w),
                    )
                }
            }
        }
    }
}

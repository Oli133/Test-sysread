package com.asnidev.sysreadout.ui

import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.asnidev.sysreadout.R
import com.asnidev.sysreadout.data.CustomFontInfo

data class FontOption(
    val id: String,
    val name: String,
    val family: FontFamily,
    val license: String? = null,
    val licenseFile: String? = null,
)

object Fonts {
    val BUNDLED: List<FontOption> = listOf(
        FontOption("system-mono", "system mono", FontFamily.Monospace),
        FontOption("system-sans", "system sans", FontFamily.SansSerif),
        FontOption(
            "jetbrains-mono",
            "JetBrains Mono",
            FontFamily(
                Font(R.font.jetbrainsmono_regular, FontWeight.Normal),
                Font(R.font.jetbrainsmono_bold, FontWeight.Bold),
            ),
            "OFL 1.1",
            "JetBrainsMono-OFL.txt",
        ),
        FontOption(
            "ibm-plex-mono",
            "IBM Plex Mono",
            FontFamily(
                Font(R.font.ibmplexmono_regular, FontWeight.Normal),
                Font(R.font.ibmplexmono_bold, FontWeight.Bold),
            ),
            "OFL 1.1",
            "IBMPlexMono-OFL.txt",
        ),
        FontOption(
            "space-mono",
            "Space Mono",
            FontFamily(
                Font(R.font.spacemono_regular, FontWeight.Normal),
                Font(R.font.spacemono_bold, FontWeight.Bold),
            ),
            "OFL 1.1",
            "SpaceMono-OFL.txt",
        ),
        FontOption(
            "share-tech-mono",
            "Share Tech Mono",
            FontFamily(Font(R.font.sharetechmono_regular, FontWeight.Normal)),
            "OFL 1.1",
            "ShareTechMono-OFL.txt",
        ),
        FontOption(
            "vt323",
            "VT323",
            FontFamily(Font(R.font.vt323_regular, FontWeight.Normal)),
            "OFL 1.1",
            "VT323-OFL.txt",
        ),
        FontOption(
            "px437-vga",
            "Px437 IBM VGA 8x16",
            FontFamily(Font(R.font.px437_ibm_vga, FontWeight.Normal)),
            "CC BY-SA 4.0 · VileR, int10h.org",
            "Px437-CC-BY-SA-4.0.txt",
        ),
        FontOption(
            "major-mono",
            "Major Mono Display",
            FontFamily(Font(R.font.majormonodisplay_regular, FontWeight.Normal)),
            "OFL 1.1",
            "MajorMonoDisplay-OFL.txt",
        ),
        FontOption(
            "press-start",
            "Press Start 2P",
            FontFamily(Font(R.font.pressstart2p_regular, FontWeight.Normal)),
            "OFL 1.1",
            "PressStart2P-OFL.txt",
        ),
        FontOption(
            "silkscreen",
            "Silkscreen",
            FontFamily(
                Font(R.font.silkscreen_regular, FontWeight.Normal),
                Font(R.font.silkscreen_bold, FontWeight.Bold),
            ),
            "OFL 1.1",
            "Silkscreen-OFL.txt",
        ),
    )

    private val customCache = mutableMapOf<String, FontFamily>()

    fun familyFor(id: String, customFonts: List<CustomFontInfo>): FontFamily {
        BUNDLED.find { it.id == id }?.let { return it.family }
        customFonts.find { it.id == id }?.let { info ->
            return customCache.getOrPut(info.id) {
                runCatching { FontFamily(Typeface.createFromFile(info.path)) }
                    .getOrDefault(FontFamily.Monospace)
            }
        }
        return FontFamily.Monospace
    }

    fun nameFor(id: String, customFonts: List<CustomFontInfo>): String =
        BUNDLED.find { it.id == id }?.name
            ?: customFonts.find { it.id == id }?.name
            ?: "system mono"
}

package com.asnidev.sysreadout.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.json.JSONArray
import org.json.JSONObject

enum class TextCase { AS_IS, LOWER, UPPER }

fun TextCase.applyTo(s: String): String = when (this) {
    TextCase.AS_IS -> s
    TextCase.LOWER -> s.lowercase()
    TextCase.UPPER -> s.uppercase()
}

data class CrtConfig(
    val glow: Float = 0.25f,
    val scanlines: Float = 0.22f,
    val vignette: Float = 0.30f,
    val curvature: Float = 0f,
    val fringe: Float = 0f,
    val flicker: Float = 0f,
    val grain: Float = 0f,
    val menuToo: Boolean = false,
) {
    val isOff: Boolean
        get() = glow <= 0f && scanlines <= 0f && vignette <= 0f &&
            curvature <= 0f && fringe <= 0f && flicker <= 0f && grain <= 0f

    fun clamped(): CrtConfig = CrtConfig(
        glow = glow.coerceIn(0f, 1f),
        scanlines = scanlines.coerceIn(0f, 1f),
        vignette = vignette.coerceIn(0f, 1f),
        curvature = curvature.coerceIn(0f, 1f),
        fringe = fringe.coerceIn(0f, 1f),
        flicker = flicker.coerceIn(0f, 1f),
        grain = grain.coerceIn(0f, 1f),
        menuToo = menuToo,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("glow", glow.toDouble())
        put("scanlines", scanlines.toDouble())
        put("vignette", vignette.toDouble())
        put("curvature", curvature.toDouble())
        put("fringe", fringe.toDouble())
        put("flicker", flicker.toDouble())
        put("grain", grain.toDouble())
        put("menuToo", menuToo)
    }

    companion object {
        val OFF = CrtConfig(0f, 0f, 0f, 0f, 0f, 0f, 0f, false)

        fun fromJson(obj: JSONObject?, fallback: CrtConfig = OFF): CrtConfig {
            if (obj == null) return fallback
            return CrtConfig(
                glow = obj.optDouble("glow", fallback.glow.toDouble()).toFloat(),
                scanlines = obj.optDouble("scanlines", fallback.scanlines.toDouble()).toFloat(),
                vignette = obj.optDouble("vignette", fallback.vignette.toDouble()).toFloat(),
                curvature = obj.optDouble("curvature", fallback.curvature.toDouble()).toFloat(),
                fringe = obj.optDouble("fringe", fallback.fringe.toDouble()).toFloat(),
                flicker = obj.optDouble("flicker", fallback.flicker.toDouble()).toFloat(),
                grain = obj.optDouble("grain", fallback.grain.toDouble()).toFloat(),
                menuToo = obj.optBoolean("menuToo", fallback.menuToo),
            ).clamped()
        }
    }
}

data class TextSpec(
    val font: String,
    val size: Float,
    val bold: Boolean = false,
    val color: Long,
    val case: TextCase = TextCase.AS_IS,
    val spacing: Float = 0f,
) {
    fun clamped(): TextSpec = copy(
        size = size.coerceIn(6f, 120f),
        spacing = spacing.coerceIn(-0.15f, 0.5f),
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("font", font)
        put("size", size.toDouble())
        put("bold", bold)
        put("color", formatColorHex(color))
        put("case", case.name)
        put("spacing", spacing.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject?, fallback: TextSpec): TextSpec {
            if (obj == null) return fallback
            val parsedColor = when (val raw = obj.opt("color")) {
                is Number -> raw.toLong()
                is String -> parseColorHex(raw) ?: fallback.color
                else -> fallback.color
            }
            val parsedCase = runCatching {
                TextCase.valueOf(obj.optString("case", fallback.case.name))
            }.getOrDefault(fallback.case)
            return TextSpec(
                font = obj.optString("font", fallback.font).ifBlank { fallback.font },
                size = obj.optDouble("size", fallback.size.toDouble()).toFloat(),
                bold = obj.optBoolean("bold", fallback.bold),
                color = parsedColor,
                case = parsedCase,
                spacing = obj.optDouble("spacing", fallback.spacing.toDouble()).toFloat(),
            ).clamped()
        }
    }
}

data class Theme(
    val background: Long = 0xFF050807L,
    val accent: Long = 0xFF3DDC84L,
    val backing: Long = 0xFF050807L,
    val prefix: String = "> ",
    val crt: CrtConfig = CrtConfig(),
    val clock: TextSpec = TextSpec("jetbrains-mono", 48f, true, 0xFFE8ECE9L, TextCase.AS_IS, 0.02f),
    val date: TextSpec = TextSpec("jetbrains-mono", 14f, false, 0xFF8A938DL, TextCase.LOWER, 0.02f),
    val menu: TextSpec = TextSpec("jetbrains-mono", 18f, false, 0xFFE8ECE9L, TextCase.LOWER, 0f),
    val drawer: TextSpec = TextSpec("jetbrains-mono", 16f, false, 0xFFE8ECE9L, TextCase.LOWER, 0f),
    val log: TextSpec = TextSpec("jetbrains-mono", 10f, false, 0xFF287A4EL, TextCase.AS_IS, 0f),
    val banner: TextSpec = TextSpec("jetbrains-mono", 10f, true, 0xFF3DDC84L, TextCase.UPPER, 0.04f),
) {
    fun replacingFont(oldId: String, newId: String): Theme = copy(
        clock = if (clock.font == oldId) clock.copy(font = newId) else clock,
        date = if (date.font == oldId) date.copy(font = newId) else date,
        menu = if (menu.font == oldId) menu.copy(font = newId) else menu,
        drawer = if (drawer.font == oldId) drawer.copy(font = newId) else drawer,
        log = if (log.font == oldId) log.copy(font = newId) else log,
        banner = if (banner.font == oldId) banner.copy(font = newId) else banner,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("background", formatColorHex(background))
        put("accent", formatColorHex(accent))
        put("backing", formatColorHex(backing))
        put("prefix", prefix)
        put("crt", crt.toJson())
        put("clock", clock.toJson())
        put("date", date.toJson())
        put("menu", menu.toJson())
        put("drawer", drawer.toJson())
        put("log", log.toJson())
        put("banner", banner.toJson())
    }

    companion object {
        val DEFAULT = Theme()

        fun fromJson(obj: JSONObject?, fallback: Theme = DEFAULT): Theme {
            if (obj == null) return fallback
            fun readColor(key: String, def: Long): Long = when (val raw = obj.opt(key)) {
                is Number -> raw.toLong()
                is String -> parseColorHex(raw) ?: def
                else -> def
            }
            return Theme(
                background = readColor("background", fallback.background),
                accent = readColor("accent", fallback.accent),
                backing = readColor("backing", fallback.backing),
                prefix = obj.optString("prefix", fallback.prefix).take(8),
                crt = CrtConfig.fromJson(obj.optJSONObject("crt"), fallback.crt),
                clock = TextSpec.fromJson(obj.optJSONObject("clock"), fallback.clock),
                date = TextSpec.fromJson(obj.optJSONObject("date"), fallback.date),
                menu = TextSpec.fromJson(obj.optJSONObject("menu"), fallback.menu),
                drawer = TextSpec.fromJson(obj.optJSONObject("drawer"), fallback.drawer),
                log = TextSpec.fromJson(obj.optJSONObject("log"), fallback.log),
                banner = TextSpec.fromJson(obj.optJSONObject("banner"), fallback.banner),
            )
        }
    }
}

data class Preset(val name: String, val theme: Theme)

enum class StyleElement(val id: String, val title: String) {
    CLOCK("clock", "clock"),
    DATE("date", "date"),
    MENU("menu", "menu"),
    DRAWER("drawer", "drawer"),
    LOG("log", "log"),
    BANNER("banner", "banner"),
}

fun Theme.specFor(el: StyleElement): TextSpec = when (el) {
    StyleElement.CLOCK -> clock
    StyleElement.DATE -> date
    StyleElement.MENU -> menu
    StyleElement.DRAWER -> drawer
    StyleElement.LOG -> log
    StyleElement.BANNER -> banner
}

fun Theme.withSpec(el: StyleElement, spec: TextSpec): Theme = when (el) {
    StyleElement.CLOCK -> copy(clock = spec)
    StyleElement.DATE -> copy(date = spec)
    StyleElement.MENU -> copy(menu = spec)
    StyleElement.DRAWER -> copy(drawer = spec)
    StyleElement.LOG -> copy(log = spec)
    StyleElement.BANNER -> copy(banner = spec)
}

fun parseColorHex(raw: String): Long? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    val parsed = clean.toLongOrNull(16) ?: return null
    return if (clean.length == 6) (0xFF000000L or parsed) else parsed
}

fun formatColorHex(color: Long): String =
    "#%08X".format(color and 0xFFFFFFFFL)

fun Theme.withOled(oled: Boolean): Theme {
    if (!oled) return this
    val bgColor = Color(background)
    return if (bgColor.luminance() > 0.5f) {
        copy(
            background = 0xFF000000L,
            backing = 0xFF000000L,
            clock = clock.copy(color = 0xFFE8ECE9L),
            date = date.copy(color = 0xFF8A938DL),
            menu = menu.copy(color = 0xFFE8ECE9L),
            drawer = drawer.copy(color = 0xFFE8ECE9L),
            log = log.copy(color = accent),
            banner = banner.copy(color = accent),
        )
    } else {
        copy(background = 0xFF000000L, backing = 0xFF000000L)
    }
}

val PREFIX_CHOICES = listOf("> ", "$ ", "· ", "0{n} ", "[{n}] ", "")

val BUILT_IN_PRESETS: List<Preset> = listOf(
    Preset(
        "green phosphor",
        Theme(
            background = 0xFF020E05L, accent = 0xFF33FF33L, backing = 0xFF020E05L, prefix = "$ ",
            crt = CrtConfig(0.55f, 0.38f, 0.35f, 0.14f, 0f, 0.08f, 0.12f, false),
            clock = TextSpec("vt323", 64f, false, 0xFF44FF44L, TextCase.AS_IS, 0.02f),
            date = TextSpec("vt323", 22f, false, 0xFF28AA28L, TextCase.UPPER, 0.04f),
            menu = TextSpec("vt323", 28f, false, 0xFF44FF44L, TextCase.LOWER, 0.01f),
            drawer = TextSpec("vt323", 24f, false, 0xFF44FF44L, TextCase.LOWER, 0f),
            log = TextSpec("vt323", 14f, false, 0xFF1A7A1AL, TextCase.AS_IS, 0f),
            banner = TextSpec("vt323", 14f, false, 0xFF33FF33L, TextCase.UPPER, 0.05f),
        ),
    ),
    Preset("sysreadout", Theme.DEFAULT),
    Preset(
        "amber crt",
        Theme(
            background = 0xFF0E0800L, accent = 0xFFFFB000L, backing = 0xFF0E0800L, prefix = "0{n} ",
            crt = CrtConfig(0.5f, 0.35f, 0.35f, 0.12f, 0f, 0.06f, 0.10f, false),
            clock = TextSpec("px437-vga", 48f, false, 0xFFFFC030L, TextCase.AS_IS, 0f),
            date = TextSpec("px437-vga", 14f, false, 0xFFB07810L, TextCase.UPPER, 0.04f),
            menu = TextSpec("px437-vga", 18f, false, 0xFFFFB820L, TextCase.LOWER, 0f),
            drawer = TextSpec("px437-vga", 16f, false, 0xFFFFB820L, TextCase.LOWER, 0f),
            log = TextSpec("px437-vga", 10f, false, 0xFF8A5808L, TextCase.AS_IS, 0f),
            banner = TextSpec("px437-vga", 10f, false, 0xFFFFB000L, TextCase.UPPER, 0.04f),
        ),
    ),
    Preset(
        "clean",
        Theme(
            background = 0xFF0A0C10L, accent = 0xFF5C9DFFL, backing = 0xFF141820L, prefix = "",
            crt = CrtConfig.OFF,
            clock = TextSpec("system-sans", 56f, false, 0xFFF2F4F8L, TextCase.AS_IS, -0.02f),
            date = TextSpec("system-sans", 15f, false, 0xFF8C96A6L, TextCase.AS_IS, 0f),
            menu = TextSpec("system-sans", 20f, false, 0xFFE6EAF0L, TextCase.AS_IS, 0f),
            drawer = TextSpec("system-sans", 17f, false, 0xFFE6EAF0L, TextCase.AS_IS, 0f),
            log = TextSpec("ibm-plex-mono", 10f, false, 0xFF425066L, TextCase.AS_IS, 0f),
            banner = TextSpec("ibm-plex-mono", 10f, true, 0xFF5C9DFFL, TextCase.UPPER, 0.04f),
        ),
    ),
    Preset(
        "paper",
        Theme(
            background = 0xFFF4F1EAL, accent = 0xFF1E1E1EL, backing = 0xFFF4F1EAL, prefix = "· ",
            crt = CrtConfig.OFF,
            clock = TextSpec("space-mono", 52f, true, 0xFF1A1A1AL, TextCase.AS_IS, -0.03f),
            date = TextSpec("space-mono", 14f, false, 0xFF6B6860L, TextCase.LOWER, 0.02f),
            menu = TextSpec("space-mono", 19f, false, 0xFF1A1A1AL, TextCase.LOWER, 0f),
            drawer = TextSpec("space-mono", 16f, false, 0xFF1A1A1AL, TextCase.LOWER, 0f),
            log = TextSpec("ibm-plex-mono", 10f, false, 0xFFA09A8EL, TextCase.AS_IS, 0f),
            banner = TextSpec("ibm-plex-mono", 10f, true, 0xFF1E1E1EL, TextCase.UPPER, 0.04f),
        ),
    ),
    Preset(
        "arcade",
        Theme(
            background = 0xFF0B0221L, accent = 0xFFFF3EA5L, backing = 0xFF0B0221L, prefix = "[{n}] ",
            crt = CrtConfig(0.5f, 0.45f, 0.35f, 0.25f, 0.4f, 0.05f, 0.08f, true),
            clock = TextSpec("press-start", 30f, false, 0xFF00F0FFL, TextCase.AS_IS, 0.02f),
            date = TextSpec("silkscreen", 13f, false, 0xFFFF3EA5L, TextCase.UPPER, 0.04f),
            menu = TextSpec("silkscreen", 17f, false, 0xFFFFFFFFL, TextCase.UPPER, 0.02f),
            drawer = TextSpec("silkscreen", 15f, false, 0xFFFFFFFFL, TextCase.UPPER, 0.02f),
            log = TextSpec("silkscreen", 10f, false, 0xFF6A3890L, TextCase.UPPER, 0f),
            banner = TextSpec("silkscreen", 10f, true, 0xFFFF3EA5L, TextCase.UPPER, 0.04f),
        ),
    ),
    Preset(
        "lime",
        Theme(
            background = 0xFF050608L, accent = 0xFFB4FF39L, backing = 0xFF050608L, prefix = "$ ",
            crt = CrtConfig(0.45f, 0.28f, 0.25f, 0f, 0f, 0f, 0f, true),
            clock = TextSpec("major-mono", 52f, false, 0xFFB4FF39L, TextCase.LOWER, 0.04f),
            date = TextSpec("share-tech-mono", 15f, false, 0xFF708268L, TextCase.UPPER, 0.08f),
            menu = TextSpec("share-tech-mono", 20f, false, 0xFFE8F5E0L, TextCase.LOWER, 0.02f),
            drawer = TextSpec("share-tech-mono", 17f, false, 0xFFE8F5E0L, TextCase.LOWER, 0.01f),
            log = TextSpec("share-tech-mono", 10f, false, 0xFF425238L, TextCase.AS_IS, 0f),
            banner = TextSpec("share-tech-mono", 11f, false, 0xFFB4FF39L, TextCase.UPPER, 0.06f),
        ),
    ),
    Preset(
        "minimal",
        Theme(
            background = 0xFF000000L, accent = 0xFFFFFFFFL, backing = 0xFF000000L, prefix = "",
            crt = CrtConfig.OFF,
            clock = TextSpec("system-mono", 44f, false, 0xFFFFFFFFL, TextCase.AS_IS, 0f),
            date = TextSpec("system-mono", 13f, false, 0xFF707070L, TextCase.LOWER, 0.02f),
            menu = TextSpec("system-mono", 18f, false, 0xFFDCDCDCL, TextCase.LOWER, 0f),
            drawer = TextSpec("system-mono", 16f, false, 0xFFDCDCDCL, TextCase.LOWER, 0f),
            log = TextSpec("system-mono", 10f, false, 0xFF3C3C3CL, TextCase.AS_IS, 0f),
            banner = TextSpec("system-mono", 10f, false, 0xFF888888L, TextCase.UPPER, 0.04f),
        ),
    ),
    Preset(
        "nord",
        Theme(
            background = 0xFF2E3440L, accent = 0xFF88C0D0L, backing = 0xFF3B4252L, prefix = "· ",
            crt = CrtConfig.OFF,
            clock = TextSpec("ibm-plex-mono", 50f, false, 0xFFECEFF4L, TextCase.AS_IS, -0.02f),
            date = TextSpec("ibm-plex-mono", 14f, false, 0xFFD8DEE9L, TextCase.LOWER, 0.02f),
            menu = TextSpec("ibm-plex-mono", 18f, false, 0xFFECEFF4L, TextCase.LOWER, 0f),
            drawer = TextSpec("ibm-plex-mono", 16f, false, 0xFFECEFF4L, TextCase.LOWER, 0f),
            log = TextSpec("ibm-plex-mono", 10f, false, 0xFF616E88L, TextCase.AS_IS, 0f),
            banner = TextSpec("ibm-plex-mono", 10f, true, 0xFF88C0D0L, TextCase.UPPER, 0.04f),
        ),
    ),
    Preset(
        "solarized dark",
        Theme(
            background = 0xFF002B36L, accent = 0xFF2AA198L, backing = 0xFF073642L, prefix = "$ ",
            crt = CrtConfig(0.15f, 0.12f, 0.2f, 0f, 0f, 0f, 0f, false),
            clock = TextSpec("jetbrains-mono", 48f, true, 0xFF93A1A1L, TextCase.AS_IS, 0f),
            date = TextSpec("jetbrains-mono", 14f, false, 0xFF657B83L, TextCase.LOWER, 0.02f),
            menu = TextSpec("jetbrains-mono", 18f, false, 0xFFEEE8D5L, TextCase.LOWER, 0f),
            drawer = TextSpec("jetbrains-mono", 16f, false, 0xFFEEE8D5L, TextCase.LOWER, 0f),
            log = TextSpec("jetbrains-mono", 10f, false, 0xFF586E75L, TextCase.AS_IS, 0f),
            banner = TextSpec("jetbrains-mono", 10f, true, 0xFFB58900L, TextCase.UPPER, 0.04f),
        ),
    ),
    Preset(
        "iceberg",
        Theme(
            background = 0xFF070C14L, accent = 0xFF68E8FFL, backing = 0xFF0E1826L, prefix = "> ",
            crt = CrtConfig(0.4f, 0.22f, 0.28f, 0.06f, 0.15f, 0f, 0.04f, false),
            clock = TextSpec("share-tech-mono", 54f, false, 0xFFE8F7FFL, TextCase.AS_IS, 0.02f),
            date = TextSpec("share-tech-mono", 14f, false, 0xFF7CA7C4L, TextCase.UPPER, 0.05f),
            menu = TextSpec("share-tech-mono", 19f, false, 0xFFD9EEFFL, TextCase.LOWER, 0.01f),
            drawer = TextSpec("share-tech-mono", 16f, false, 0xFFD9EEFFL, TextCase.LOWER, 0.01f),
            log = TextSpec("jetbrains-mono", 10f, false, 0xFF3E6785L, TextCase.AS_IS, 0f),
            banner = TextSpec("share-tech-mono", 10f, false, 0xFF68E8FFL, TextCase.UPPER, 0.06f),
        ),
    ),
    Preset(
        "blood terminal",
        Theme(
            background = 0xFF0D0204L, accent = 0xFFFF3B4EL, backing = 0xFF1A0508L, prefix = "> ",
            crt = CrtConfig(0.5f, 0.35f, 0.38f, 0.1f, 0.18f, 0.05f, 0.1f, true),
            clock = TextSpec("vt323", 62f, false, 0xFFFF5A68L, TextCase.AS_IS, 0.02f),
            date = TextSpec("vt323", 20f, false, 0xFFB83240L, TextCase.UPPER, 0.04f),
            menu = TextSpec("px437-vga", 18f, false, 0xFFFFC5CBL, TextCase.LOWER, 0f),
            drawer = TextSpec("px437-vga", 16f, false, 0xFFFFC5CBL, TextCase.LOWER, 0f),
            log = TextSpec("px437-vga", 10f, false, 0xFF8C1D28L, TextCase.AS_IS, 0f),
            banner = TextSpec("px437-vga", 10f, false, 0xFFFF3B4EL, TextCase.UPPER, 0.04f),
        ),
    ),
)

fun presetsToJson(list: List<Preset>): String = JSONArray().apply {
    list.forEach { p ->
        put(JSONObject().apply {
            put("name", p.name)
            put("theme", p.theme.toJson())
        })
    }
}.toString()

fun presetsFromJson(raw: String?): List<Preset> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue
                val theme = Theme.fromJson(obj.optJSONObject("theme"))
                add(Preset(name, theme))
            }
        }
    }.getOrDefault(emptyList())
}

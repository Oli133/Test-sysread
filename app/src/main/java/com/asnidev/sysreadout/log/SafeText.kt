package com.asnidev.sysreadout.log

private val ANSI_CSI = Regex("\\x1B\\[[0-9;?]*[ -/]*[@-~]")

fun safeTextLine(s: String, max: Int = 200): String {
    val stripped = ANSI_CSI.replace(s, " ")
    val out = StringBuilder(stripped.length)
    var marks = 0
    var i = 0
    while (i < stripped.length) {
        val cp = stripped.codePointAt(i)
        val count = Character.charCount(cp)
        when {
            cp <= 0x1F || cp in 0x7F..0x9F || cp == 0x2028 || cp == 0x2029 -> {
                out.append(' ')
                marks = 0
            }
            cp in 0x200B..0x200F || cp in 0x202A..0x202E || cp in 0x2060..0x206F || cp == 0xFEFF || cp == 0x00AD -> {}
            cp in 0x0300..0x036F || cp in 0x1AB0..0x1AFF || cp in 0x1DC0..0x1DFF || cp in 0x20D0..0x20FF || cp in 0xFE20..0xFE2F -> {
                if (marks++ < 2) out.appendCodePoint(cp)
            }
            else -> {
                out.appendCodePoint(cp)
                marks = 0
            }
        }
        i += count
    }
    val clean = out.toString().replace(Regex(" {2,}"), " ").trim()
    return if (clean.length <= max) clean else clean.take((max - 1).coerceAtLeast(0)).trimEnd() + "…"
}

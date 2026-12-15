package com.asnidev.sysreadout.monitor

import androidx.annotation.Keep
import java.io.File

@Keep
class ShellService : IShellService.Stub() {
    private val allowedPrefixes = listOf(
        "ps ",
        "logcat ",
        "dumpsys power",
        "dumpsys batterystats",
        "cat /proc/",
        "cat /sys/class/thermal/",
        "pm grant ",
        "appops set ",
        "settings put secure ",
    )

    override fun exec(cmd: String): String {
        val trimmed = cmd.trim()
        if (allowedPrefixes.none { trimmed.startsWith(it) }) {
            return "ERR: disallowed command"
        }
        return runCatching {
            val proc = ProcessBuilder("sh", "-c", trimmed)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            proc.waitFor()
            out.take(64 * 1024)
        }.getOrElse { "ERR: ${it.message}" }
    }

    override fun readFile(path: String): String {
        if (!path.startsWith("/proc/") && !path.startsWith("/sys/")) return ""
        return runCatching { File(path).readText().take(32 * 1024) }.getOrDefault("")
    }

    override fun destroy() {
        System.exit(0)
    }
}

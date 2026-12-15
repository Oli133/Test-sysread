package com.asnidev.sysreadout.system

import android.content.Context
import android.os.Build
import com.asnidev.sysreadout.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CrashGuard(private val context: Context) {
    private val prefs = context.getSharedPreferences("crash_guard", Context.MODE_PRIVATE)
    private val crashFile = File(context.filesDir, "last_crash.txt")

    @Volatile
    var safeMode: Boolean = false
        private set

    fun install() {
        val now = System.currentTimeMillis()
        val prev = prefs.getLong("last_boot", 0L)
        val count = if (now - prev in 1..15_000L) prefs.getInt("boot_crashes", 0) + 1 else 0
        prefs.edit().putLong("last_boot", now).putInt("boot_crashes", count).apply()
        safeMode = prefs.getBoolean("safe_mode", false) || count >= 2
        if (safeMode) prefs.edit().putBoolean("safe_mode", true).apply()

        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            recordCrash(thread.name, throwable)
            prevHandler?.uncaughtException(thread, throwable)
        }
    }

    fun markHealthy() {
        prefs.edit().putInt("boot_crashes", 0).apply()
    }

    fun leaveSafeMode() {
        safeMode = false
        prefs.edit().putBoolean("safe_mode", false).putInt("boot_crashes", 0).apply()
    }

    fun readReport(): String? = runCatching {
        if (crashFile.exists()) crashFile.readText() else null
    }.getOrNull()

    fun deleteReport() {
        runCatching { crashFile.delete() }
    }

    private fun recordCrash(threadName: String, t: Throwable) {
        runCatching {
            val sw = StringWriter()
            t.printStackTrace(PrintWriter(sw))
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val report = buildString {
                appendLine("SysReadout ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · $ts")
                appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("Thread: $threadName")
                appendLine()
                append(sw.toString())
            }
            crashFile.writeText(report)
        }
    }
}

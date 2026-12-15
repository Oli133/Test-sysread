package com.asnidev.sysreadout.log

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BannerContext(
    val device: String,
    val model: String,
    val maker: String,
    val android: String,
    val api: String,
    val kernel: String,
    val build: String,
    val uptime: String,
    val battery: String,
)

object BannerText {
    val VARIABLES = listOf(
        "year", "date", "time", "weekday", "device", "model",
        "maker", "android", "api", "kernel", "build", "uptime", "battery",
    )
    private val SAFE_VARIABLES = setOf("year", "date", "time", "weekday", "battery")
    private val TOKEN = Regex("\\{(\\w+)\\}")

    fun render(template: String, ctx: BannerContext, safeOnly: Boolean = false): List<String> {
        if (template.isBlank()) return emptyList()
        val now = Date()
        val lines = template.split('\n').map { line ->
            TOKEN.replace(line.trimEnd('\r')) { match ->
                val name = match.groupValues[1]
                if (safeOnly && name !in SAFE_VARIABLES) return@replace ""
                when (name) {
                    "year" -> SimpleDateFormat("yyyy", Locale.US).format(now)
                    "date" -> SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
                    "time" -> SimpleDateFormat("HH:mm", Locale.US).format(now)
                    "weekday" -> SimpleDateFormat("EEEE", Locale.getDefault()).format(now)
                    "device" -> ctx.device
                    "model" -> ctx.model
                    "maker" -> ctx.maker
                    "android" -> ctx.android
                    "api" -> ctx.api
                    "kernel" -> ctx.kernel
                    "build" -> ctx.build
                    "uptime" -> ctx.uptime
                    "battery" -> ctx.battery
                    else -> match.value
                }
            }
        }
        return if (safeOnly && lines.all { it.isBlank() }) emptyList() else lines
    }
}

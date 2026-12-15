package com.asnidev.sysreadout.log

import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

sealed interface SunDay {
    data class Normal(val rise: Date, val set: Date) : SunDay
    data object AlwaysUp : SunDay
    data object AlwaysDown : SunDay
}

object Sun {
    private const val RAD = Math.PI / 180.0
    private const val DEG = 180.0 / Math.PI
    private const val SYNODIC = 29.530588853
    private const val NEW_MOON_2000 = 947_182_440_000L

    fun calculateDay(latitude: Double, longitude: Double, nowMs: Long = System.currentTimeMillis()): SunDay {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val epochDay = floor(cal.timeInMillis / 86_400_000.0)
        val n = epochDay + 2_440_588.0 - 2_451_545.0 + 0.0008
        val meanNoon = n - longitude / 360.0
        val m = ((357.5291 + 0.98560028 * meanNoon) % 360.0) * RAD
        val center = 1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m)
        val lambda = ((m * DEG + center + 180.0 + 102.9372) % 360.0) * RAD
        val transit = 2_451_545.0 + meanNoon + 0.0053 * sin(m) - 0.0069 * sin(2 * lambda)
        val decl = asin(sin(lambda) * sin(23.4397 * RAD))
        val phi = latitude * RAD
        val cosHour = (sin(-0.833 * RAD) - sin(phi) * sin(decl)) / (cos(phi) * cos(decl))
        if (cosHour < -1.0) return SunDay.AlwaysUp
        if (cosHour > 1.0) return SunDay.AlwaysDown
        val hour = (acos(cosHour) * DEG) / 360.0
        fun toDate(jd: Double) = Date(((jd - 2_440_587.5) * 86_400_000.0).toLong())
        return SunDay.Normal(toDate(transit - hour), toDate(transit + hour))
    }

    fun moonPhase(nowMs: Long = System.currentTimeMillis()): String {
        val days = (nowMs - NEW_MOON_2000) / 86_400_000.0
        val age = ((days % SYNODIC) + SYNODIC) % SYNODIC
        val lit = (((1.0 - cos((2.0 * Math.PI * age) / SYNODIC)) / 2.0) * 100.0).roundToInt()
        val phase = when {
            age < 1.85 -> "new"
            age < 5.54 -> "waxing crescent"
            age < 9.23 -> "first quarter"
            age < 12.92 -> "waxing gibbous"
            age < 16.61 -> "full"
            age < 20.30 -> "waning gibbous"
            age < 23.99 -> "last quarter"
            age < 27.68 -> "waning crescent"
            else -> "new"
        }
        val toFull = (((SYNODIC / 2.0 - age) % SYNODIC) + SYNODIC) % SYNODIC
        return "$phase $lit%  full in ${toFull.roundToInt()}d"
    }
}

package com.asnidev.sysreadout.monitor

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import java.util.Calendar

data class AppUsageStat(val pkg: String, val foregroundMs: Long)
data class AppTrafficStat(val uid: Int, val rxBytes: Long, val txBytes: Long) {
    val totalBytes: Long get() = rxBytes + txBytes
}

class UsageSource(private val context: Context) {
    private val usm = context.getSystemService(UsageStatsManager::class.java)
    private val nsm = context.getSystemService(NetworkStatsManager::class.java)
    private val appOps = context.getSystemService(AppOpsManager::class.java)

    fun hasAccess(): Boolean = runCatching {
        val ops = appOps ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    private fun startOfDayMs(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun startOfMonthMs(): Long = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun todayScreenAndUnlocks(): Pair<Long, Int>? {
        if (!hasAccess()) return null
        val start = startOfDayMs()
        val now = System.currentTimeMillis()
        var unlocks = 0
        var totalMs = 0L
        runCatching {
            val events = usm.queryEvents(start, now)
            val ev = UsageEvents.Event()
            var interactiveStart: Long? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                when (ev.eventType) {
                    UsageEvents.Event.KEYGUARD_HIDDEN -> unlocks++
                    UsageEvents.Event.SCREEN_INTERACTIVE -> interactiveStart = ev.timeStamp
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                        if (interactiveStart != null) {
                            totalMs += (ev.timeStamp - interactiveStart).coerceAtLeast(0L)
                            interactiveStart = null
                        }
                    }
                }
            }
            if (interactiveStart != null) {
                totalMs += (now - interactiveStart).coerceAtLeast(0L)
            }
        }
        return totalMs to unlocks
    }

    fun topScreenTimeToday(limit: Int): List<AppUsageStat> {
        if (!hasAccess()) return emptyList()
        val start = startOfDayMs()
        val now = System.currentTimeMillis()
        return runCatching {
            val agg = usm.queryAndAggregateUsageStats(start, now)
            agg.values
                .filter { it.totalTimeInForeground > 0L }
                .sortedByDescending { it.totalTimeInForeground }
                .take(limit)
                .map { AppUsageStat(it.packageName, it.totalTimeInForeground) }
        }.getOrDefault(emptyList())
    }

    fun recentForegroundTransitions(sinceMs: Long): List<Pair<String, Boolean>> {
        if (!hasAccess()) return emptyList()
        val now = System.currentTimeMillis()
        val out = mutableListOf<Pair<String, Boolean>>()
        runCatching {
            val events = usm.queryEvents(sinceMs, now)
            val ev = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    out.add(ev.packageName to true)
                } else if (ev.eventType == UsageEvents.Event.ACTIVITY_PAUSED) {
                    out.add(ev.packageName to false)
                }
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    fun monthDataTotals(): Pair<Long, Long>? {
        if (!hasAccess()) return null
        val start = startOfMonthMs()
        val now = System.currentTimeMillis()
        return runCatching {
            val wifiBucket = nsm.querySummaryForDevice(ConnectivityManager.TYPE_WIFI, null, start, now)
            val cellBucket = nsm.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, null, start, now)
            val wifi = wifiBucket.rxBytes + wifiBucket.txBytes
            val cell = cellBucket.rxBytes + cellBucket.txBytes
            wifi to cell
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    fun topTrafficToday(limit: Int): List<AppTrafficStat> {
        if (!hasAccess()) return emptyList()
        val start = startOfDayMs()
        val now = System.currentTimeMillis()
        return runCatching {
            val map = linkedMapOf<Int, Pair<Long, Long>>()
            fun addType(type: Int) {
                val stats = nsm.querySummary(type, null, start, now)
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    val cur = map[bucket.uid] ?: (0L to 0L)
                    map[bucket.uid] = (cur.first + bucket.rxBytes) to (cur.second + bucket.txBytes)
                }
                stats.close()
            }
            addType(ConnectivityManager.TYPE_WIFI)
            addType(ConnectivityManager.TYPE_MOBILE)
            map.entries
                .map { AppTrafficStat(it.key, it.value.first, it.value.second) }
                .filter { it.totalBytes > 0L }
                .sortedByDescending { it.totalBytes }
                .take(limit)
        }.getOrDefault(emptyList())
    }
}

package com.asnidev.sysreadout.log

import com.asnidev.sysreadout.apps.AppEntry
import com.asnidev.sysreadout.apps.AppRepository
import com.asnidev.sysreadout.data.LauncherPrefs
import com.asnidev.sysreadout.data.MonitorPrefs
import com.asnidev.sysreadout.monitor.DnsVpnService
import com.asnidev.sysreadout.monitor.NotifListener
import com.asnidev.sysreadout.monitor.Parsers
import com.asnidev.sysreadout.monitor.ShizukuBridge
import com.asnidev.sysreadout.monitor.ShizukuState
import com.asnidev.sysreadout.monitor.UsageSource
import java.util.Locale

data class LogTable(
    val title: String,
    val header: String,
    val rows: List<String>,
    val items: List<FeedItem>,
)

data class LogFrame(
    val banner: List<String> = emptyList(),
    val pinned: List<String> = emptyList(),
    val tables: List<LogTable> = emptyList(),
    val stream: List<StreamLine> = emptyList(),
    val feed: List<FeedItem> = emptyList(),
)

class LogEngine(
    private val reader: ProbeReader,
    private val usage: UsageSource,
    private val shizuku: ShizukuBridge,
    private val appRepo: AppRepository,
) {
    private val streamLines = mutableListOf<StreamLine>()
    private val feed = FeedEngine()
    private var seq = 1L
    private var lastMonitorSampleMs = 0L
    private var lastUsageTransitionMs = System.currentTimeMillis()
    private var cachedTables: List<LogTable> = emptyList()
    private var prevBatteryLevel = -1

    fun emitEvent(tag: String, text: String) {
        val now = System.currentTimeMillis()
        streamLines.add(StreamLine(now, safeTextLine("${tag.padEnd(5, ' ')} $text", 120), seq++))
        while (streamLines.size > 80) streamLines.removeAt(0)
    }

    fun clearFeed() {
        feed.clear(seq - 1)
    }

    fun sample(
        prefs: LauncherPrefs,
        monitor: MonitorPrefs,
        apps: List<AppEntry>,
        feedCapacity: Int,
        onShizukuHint: () -> Unit,
    ): LogFrame {
        val now = System.currentTimeMillis()
        val banner = if (prefs.showBanner) BannerText.render(prefs.banner, reader.readBannerContext()) else emptyList()

        val pinned = mutableListOf<String>()
        val liveFeedMap = linkedMapOf<String, String>()

        for (id in prefs.logRows) {
            val row = reader.readProbe(id, prefs, monitor, apps) ?: continue
            pinned.add(row)
            liveFeedMap["p:$id"] = row
        }

        // System events (battery changes)
        val curBat = reader.readBatteryLevel()
        if (monitor.evSystem && prevBatteryLevel >= 0 && curBat != prevBatteryLevel) {
            emitEvent("bat", "$prevBatteryLevel% -> $curBat%")
        }
        prevBatteryLevel = curBat

        // Usage foreground app transitions
        if (monitor.evApps && usage.hasAccess()) {
            val transitions = usage.recentForegroundTransitions(lastUsageTransitionMs)
            lastUsageTransitionMs = now
            transitions.takeLast(6).forEach { (pkg, opened) ->
                val label = appRepo.packageLabel(pkg)
                emitEvent("app", "${if (opened) "+" else "-"} $label")
            }
        }

        // Notifications
        if (monitor.evNotif) {
            NotifListener.drainEvents().forEach { ev ->
                val app = appRepo.packageLabel(ev.pkg)
                val msg = if (monitor.notifTitles && ev.title.isNotBlank()) "$app: ${ev.title}" else app
                emitEvent("ntf", msg)
            }
        }

        // Local DNS monitor
        if (monitor.dnsVpn && monitor.evDns) {
            DnsVpnService.drainEvents().forEach { ev ->
                emitEvent("dns", ev.host)
            }
        }

        // Monitor tables refresh on monitor.intervalSec cadence
        if (now - lastMonitorSampleMs >= monitor.intervalSec * 1000L || cachedTables.isEmpty()) {
            lastMonitorSampleMs = now
            cachedTables = buildTables(monitor, onShizukuHint)
        }

        cachedTables.forEach { t -> t.items.forEach { it -> liveFeedMap[it.key] = it.text } }

        val feedRows = feed.update(liveFeedMap, streamLines, prefs.feedNewestAtTop, feedCapacity, prefs.showStream)

        return LogFrame(
            banner = banner,
            pinned = pinned,
            tables = cachedTables,
            stream = streamLines.takeLast(32),
            feed = feedRows,
        )
    }

    private fun buildTables(monitor: MonitorPrefs, onShizukuHint: () -> Unit): List<LogTable> {
        val tables = mutableListOf<LogTable>()
        val shizukuState = shizuku.state(monitor.shizuku)
        if (monitor.shizuku && shizukuState == ShizukuState.READY) {
            shizuku.ensureBound(true)
        }

        if (monitor.screenTime && usage.hasAccess()) {
            val stats = usage.topScreenTimeToday(monitor.screenRows)
            if (stats.isNotEmpty()) {
                val rows = stats.map { s ->
                    "%-18s %8s".format(Locale.US, appRepo.packageLabel(s.pkg).take(18), ProbeReader.shortDuration(s.foregroundMs))
                }
                val items = stats.mapIndexed { idx, s -> FeedItem("scr:$idx", "scr   ${appRepo.packageLabel(s.pkg)}  ${ProbeReader.shortDuration(s.foregroundMs)}") }
                tables.add(LogTable("screen time", "app                time", rows, items))
            }
        }

        if (monitor.traffic && usage.hasAccess()) {
            val stats = usage.topTrafficToday(monitor.trafficRows)
            if (stats.isNotEmpty()) {
                val rows = stats.map { s ->
                    "uid %-6d %8s ↓ %8s ↑".format(Locale.US, s.uid % 100000, ProbeReader.formatBytes(s.rxBytes), ProbeReader.formatBytes(s.txBytes))
                }
                val items = stats.map { s -> FeedItem("net:${s.uid}", "traf  uid ${s.uid % 100000}  ${ProbeReader.formatBytes(s.totalBytes)}") }
                tables.add(LogTable("traffic today", "uid          rx          tx", rows, items))
            }
        }

        if (monitor.notifTable && NotifListener.isEnabled(appContextSafe())) {
            val stats = NotifListener.topToday(monitor.notifRows)
            if (stats.isNotEmpty()) {
                val rows = stats.map { s -> "%-20s %4d".format(Locale.US, appRepo.packageLabel(s.pkg).take(20), s.count) }
                val items = stats.map { s -> FeedItem("ntf:${s.pkg}", "ntf   ${appRepo.packageLabel(s.pkg)} ×${s.count}") }
                tables.add(LogTable("notifications today", "app                   cnt", rows, items))
            }
        }

        if (monitor.shizuku) {
            if (shizukuState == ShizukuState.READY) {
                if (monitor.procs) {
                    val raw = shizuku.exec("ps -A -o PID,USER,%CPU,RSS,NAME")
                    if (!raw.isNullOrBlank() && !raw.startsWith("ERR:")) {
                        val procs = Parsers.parsePs(raw, monitor.appsOnly, monitor.procSort, monitor.procRows)
                        if (procs.isNotEmpty()) {
                            val rows = procs.map { p ->
                                "%5d %5.1f%% %6s  %s".format(Locale.US, p.pid, p.cpuPct, ProbeReader.formatBytes(p.rssKb * 1024L), p.name.take(24))
                            }
                            val items = procs.map { p -> FeedItem("proc:${p.pid}", "proc  ${p.name}  ${p.cpuPct}%") }
                            tables.add(LogTable("processes", "  pid    cpu    mem  name", rows, items))
                        }
                    }
                }
                if (monitor.conns) {
                    val tcp = shizuku.readFile("/proc/net/tcp").orEmpty()
                    val conns = Parsers.parseProcNet(tcp, "TCP").take(monitor.connRows)
                    if (conns.isNotEmpty()) {
                        val rows = conns.map { c -> "%-4s %-10s %s:%d".format(Locale.US, c.proto, c.state, c.remoteIp, c.remotePort) }
                        val items = conns.mapIndexed { idx, c -> FeedItem("conn:$idx", "conn  ${c.remoteIp}:${c.remotePort} ${c.state}") }
                        tables.add(LogTable("connections", "prot state      remote", rows, items))
                    }
                }
                if (monitor.wakelocks) {
                    val raw = shizuku.exec("dumpsys power")
                    if (!raw.isNullOrBlank()) {
                        val locks = Parsers.parseWakelocks(raw, monitor.wakeRows)
                        if (locks.isNotEmpty()) {
                            val rows = locks.map { w -> "%-20s %s".format(Locale.US, w.tag, w.pkg) }
                            val items = locks.mapIndexed { idx, w -> FeedItem("wake:$idx", "wake  ${w.tag}") }
                            tables.add(LogTable("wakelocks", "tag                  owner", rows, items))
                        }
                    }
                }
            } else {
                onShizukuHint()
            }
        }
        return tables
    }

    private fun appContextSafe() = com.asnidev.sysreadout.SysReadoutApp.instance
}

package com.asnidev.sysreadout.data

enum class ProcSort { CPU, MEM }

val MONITOR_INTERVALS = listOf(2, 5, 10, 30)
const val MAX_MONITOR_ROWS = 30

data class MonitorPrefs(
    val shizuku: Boolean = false,
    val shizukuTip: Boolean = false,
    val procs: Boolean = true,
    val procSort: ProcSort = ProcSort.CPU,
    val procRows: Int = 6,
    val appsOnly: Boolean = false,
    val conns: Boolean = true,
    val connRows: Int = 6,
    val resolveHosts: Boolean = true,
    val screenTime: Boolean = true,
    val screenRows: Int = 4,
    val traffic: Boolean = false,
    val trafficRows: Int = 4,
    val wakelocks: Boolean = true,
    val wakeRows: Int = 4,
    val dnsVpn: Boolean = false,
    val evDns: Boolean = true,
    val evLogcat: Boolean = true,
    val logcatWarnings: Boolean = false,
    val evNotif: Boolean = true,
    val notifTitles: Boolean = false,
    val notifTable: Boolean = true,
    val notifRows: Int = 4,
    val battery: Boolean = false,
    val batteryRows: Int = 5,
    val evApps: Boolean = true,
    val evServices: Boolean = true,
    val evScreen: Boolean = false,
    val evProcs: Boolean = true,
    val evConns: Boolean = true,
    val evSystem: Boolean = true,
    val intervalSec: Int = 5,
)

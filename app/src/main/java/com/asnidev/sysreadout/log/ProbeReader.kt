package com.asnidev.sysreadout.log

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.asnidev.sysreadout.apps.AppEntry
import com.asnidev.sysreadout.data.LauncherPrefs
import com.asnidev.sysreadout.data.MonitorPrefs
import com.asnidev.sysreadout.monitor.NotifListener
import com.asnidev.sysreadout.monitor.ShizukuBridge
import com.asnidev.sysreadout.monitor.ShizukuState
import com.asnidev.sysreadout.monitor.UsageSource
import java.io.File
import java.net.Inet4Address
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class ProbeReader(
    private val context: Context,
    private val usage: UsageSource,
    private val shizuku: ShizukuBridge,
) {
    private val am: ActivityManager? = context.getSystemService(ActivityManager::class.java)
    private val bm: BatteryManager? = context.getSystemService(BatteryManager::class.java)
    private val pm: PowerManager? = context.getSystemService(PowerManager::class.java)
    private val cm: ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)
    private val wm: WifiManager? = context.getSystemService(WifiManager::class.java)
    private val tm: TelephonyManager? = context.getSystemService(TelephonyManager::class.java)
    private val amAudio: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val alarmMgr: AlarmManager? = context.getSystemService(AlarmManager::class.java)
    private val nm: NotificationManager? = context.getSystemService(NotificationManager::class.java)
    private val sm: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val lm: LocationManager? = context.getSystemService(LocationManager::class.java)
    private val btMgr: BluetoothManager? = context.getSystemService(BluetoothManager::class.java)

    private var prevTrafficRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
    private var prevTrafficTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
    private var prevTrafficMs = SystemClock.elapsedRealtime()
    private var lastRxRate = 0L
    private var lastTxRate = 0L

    @Volatile private var fps: Float = 60f
    @Volatile private var lightLux: Float? = null
    @Volatile private var pressureHpa: Float? = null
    @Volatile private var stepsSinceBoot: Float? = null
    @Volatile private var azimuthDeg: Float? = null
    @Volatile private var pitchDeg: Float? = null
    @Volatile private var rollDeg: Float? = null
    @Volatile private var lastLocation: Location? = null
    @Volatile private var gnssUsed = 0
    @Volatile private var gnssTotal = 0

    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var sensorsRegistered = false
    private var locationRegistered = false

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_LIGHT -> lightLux = event.values.firstOrNull()
                Sensor.TYPE_PRESSURE -> pressureHpa = event.values.firstOrNull()
                Sensor.TYPE_STEP_COUNTER -> stepsSinceBoot = event.values.firstOrNull()
                Sensor.TYPE_ACCELEROMETER -> {
                    System.arraycopy(event.values, 0, gravity, 0, 3)
                    updateOrientation()
                }
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                    updateOrientation()
                }
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private val locListener = LocationListener { loc -> lastLocation = loc }

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            val total = status.satelliteCount
            var used = 0
            for (i in 0 until total) if (status.usedInFix(i)) used++
            gnssUsed = used
            gnssTotal = total
        }
    }

    private fun updateOrientation() {
        val r = FloatArray(9)
        val i = FloatArray(9)
        if (SensorManager.getRotationMatrix(r, i, gravity, geomagnetic)) {
            val ori = FloatArray(3)
            SensorManager.getOrientation(r, ori)
            azimuthDeg = ((Math.toDegrees(ori[0].toDouble()) + 360.0) % 360.0).toFloat()
            pitchDeg = Math.toDegrees(ori[1].toDouble()).toFloat()
            rollDeg = Math.toDegrees(ori[2].toDouble()).toFloat()
        }
    }

    @SuppressLint("MissingPermission")
    fun startPassiveWatches() {
        val sensorMgr = sm
        if (!sensorsRegistered && sensorMgr != null) {
            sensorsRegistered = true
            listOf(
                Sensor.TYPE_LIGHT,
                Sensor.TYPE_PRESSURE,
                Sensor.TYPE_ACCELEROMETER,
                Sensor.TYPE_MAGNETIC_FIELD,
            ).forEach { type ->
                sensorMgr.getDefaultSensor(type)?.let { s ->
                    runCatching { sensorMgr.registerListener(sensorListener, s, SensorManager.SENSOR_DELAY_NORMAL) }
                }
            }
            if (hasPerm(Manifest.permission.ACTIVITY_RECOGNITION)) {
                sensorMgr.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let { s ->
                    runCatching { sensorMgr.registerListener(sensorListener, s, SensorManager.SENSOR_DELAY_NORMAL) }
                }
            }
        }
        val locMgr = lm
        if (!locationRegistered && locMgr != null && hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)) {
            locationRegistered = true
            runCatching {
                val fused = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    locMgr.getLastKnownLocation(LocationManager.FUSED_PROVIDER)
                } else null
                lastLocation = fused
                    ?: locMgr.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locMgr.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (locMgr.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    locMgr.requestLocationUpdates(LocationManager.GPS_PROVIDER, 30_000L, 25f, locListener, Looper.getMainLooper())
                }
                locMgr.registerGnssStatusCallback(gnssCallback, Handler(Looper.getMainLooper()))
            }
        }
    }

    fun stopPassiveWatches() {
        if (sensorsRegistered) {
            runCatching { sm?.unregisterListener(sensorListener) }
            sensorsRegistered = false
        }
        if (locationRegistered) {
            runCatching {
                lm?.removeUpdates(locListener)
                lm?.unregisterGnssStatusCallback(gnssCallback)
            }
            locationRegistered = false
        }
    }

    fun updateFps(value: Float) {
        fps = value
    }

    fun hasPerm(perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    fun readBannerContext(): BannerContext {
        val bat = readBatteryLevel()
        return BannerContext(
            device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            model = Build.MODEL,
            maker = Build.MANUFACTURER,
            android = Build.VERSION.RELEASE ?: "13",
            api = Build.VERSION.SDK_INT.toString(),
            kernel = System.getProperty("os.version") ?: "linux",
            build = Build.DISPLAY,
            uptime = formatDuration(SystemClock.elapsedRealtime()),
            battery = "$bat%",
        )
    }

    fun readProbe(
        id: String,
        prefs: LauncherPrefs,
        monitor: MonitorPrefs,
        apps: List<AppEntry>,
    ): String? {
        val key = id.padEnd(maxOf(6, id.length + 1), ' ')
        val body = readProbeBody(id, prefs, monitor, apps) ?: return null
        return "$key$body"
    }

    private fun readProbeBody(
        id: String,
        prefs: LauncherPrefs,
        monitor: MonitorPrefs,
        apps: List<AppEntry>,
    ): String? {
        val shizukuReady = shizuku.state(monitor.shizuku) == ShizukuState.READY
        return when (id) {
            "time" -> {
                val now = Date()
                val hms = SimpleDateFormat("HH:mm:ss Z", Locale.US).format(now)
                "$hms  epoch ${now.time / 1000}"
            }
            "up" -> {
                val el = SystemClock.elapsedRealtime()
                val up = SystemClock.uptimeMillis()
                val awakePct = if (el > 0) ((up * 100L) / el).toInt() else 100
                "${formatDuration(el)}  awake $awakePct%"
            }
            "boot" -> {
                val count = runCatching {
                    Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
                }.getOrNull()
                val bootAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(
                    Date(System.currentTimeMillis() - SystemClock.elapsedRealtime()),
                )
                if (count != null) "#$count  started $bootAt" else "started $bootAt"
            }
            "os" -> "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})  patch ${Build.VERSION.SECURITY_PATCH}"
            "kern" -> readKernelRelease()
            "props" -> {
                val dbg = if (Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1) "adb" else "release"
                "${Build.TYPE}  abi ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"}  $dbg"
            }
            "dev" -> "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})"
            "self" -> {
                val rt = Runtime.getRuntime()
                val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
                val threads = Thread.activeCount()
                "heap ${usedMb}M  thr $threads  ${fps.roundToInt()}fps"
            }
            "cpu" -> readCpuSummary()
            "cores" -> readCores(shizukuReady)
            "load" -> {
                val raw = if (shizukuReady) shizuku.readFile("/proc/loadavg") else readFileLocal("/proc/loadavg")
                raw?.trim()?.split(Regex("\\s+"))?.take(4)?.joinToString("  ")
                    ?: "requires shizuku"
            }
            "soc" -> {
                val socName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else Build.HARDWARE
                "$socName · ${System.getProperty("os.arch") ?: Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}"
            }
            "gpu" -> "${Build.BOARD} · GLES/Vulkan ready"
            "mem" -> {
                val actMgr = am ?: return null
                val mi = ActivityManager.MemoryInfo()
                actMgr.getMemoryInfo(mi)
                val avail = formatBytes(mi.availMem)
                val total = formatBytes(mi.totalMem)
                val low = if (mi.lowMemory) " · LOW" else ""
                "$avail free / $total$low"
            }
            "vm" -> readVmSummary()
            "swap" -> readSwapSummary()
            "therm" -> readThermalSummary()
            "temps" -> readHardwareTemps(shizukuReady)
            "bat" -> readBatteryLine()
            "pwr" -> readPowerLine()
            "chg" -> readChargeCounterLine()
            "mode" -> readPowerModes()
            "net" -> readNetLine()
            "wifi" -> readWifiLine()
            "cell" -> readCellLine()
            "ip" -> readIpLine()
            "radio" -> readRadioFlags()
            "rf" -> readRfMetrics()
            "link" -> readCellLinkType()
            "tower" -> readServingCell()
            "ssid" -> readWifiSsid()
            "aps" -> readNearbyAps()
            "data" -> {
                val total = TrafficStats.getTotalRxBytes().coerceAtLeast(0L) + TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val mob = TrafficStats.getMobileRxBytes().coerceAtLeast(0L) + TrafficStats.getMobileTxBytes().coerceAtLeast(0L)
                "total ${formatBytes(total)}  mobile ${formatBytes(mob)}"
            }
            "fs" -> {
                val st = StatFs(Environment.getDataDirectory().path)
                "${formatBytes(st.availableBytes)} free / ${formatBytes(st.totalBytes)}"
            }
            "sd" -> {
                val dirs = context.getExternalFilesDirs(null)
                val ext = dirs.getOrNull(1)
                if (ext != null && Environment.getExternalStorageState(ext) == Environment.MEDIA_MOUNTED) {
                    val st = StatFs(ext.path)
                    "${formatBytes(st.availableBytes)} free / ${formatBytes(st.totalBytes)}"
                } else "none mounted"
            }
            "disp" -> readDisplayLine()
            "audio" -> readAudioLine()
            "media" -> NotifListener.activeMedia ?: if (NotifListener.isEnabled(context)) "idle" else "needs notification access"
            "alarm" -> {
                val next = alarmMgr?.nextAlarmClock
                if (next != null) {
                    SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(Date(next.triggerTime))
                } else "none set"
            }
            "env" -> {
                val parts = mutableListOf<String>()
                lightLux?.let { parts.add("${it.roundToInt()} lux") }
                pressureHpa?.let { parts.add("${it.roundToInt()} hPa") }
                if (parts.isEmpty()) "waiting for sensors" else parts.joinToString("  ")
            }
            "compass" -> {
                val az = azimuthDeg
                if (az != null) {
                    "${az.roundToInt()}° ${cardinal(az)}  pitch ${pitchDeg?.roundToInt() ?: 0}°  roll ${rollDeg?.roundToInt() ?: 0}°"
                } else "calibrating…"
            }
            "moon" -> Sun.moonPhase()
            "bt" -> readBluetoothLine()
            "debug" -> readDebugLine()
            "apps" -> {
                val work = apps.count { it.isWork }
                "${apps.size} launchable  ${prefs.hidden.size} hidden  $work work"
            }
            "gps" -> {
                if (!hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)) "needs location"
                else lastLocation?.let { loc ->
                    val spd = if (loc.hasSpeed()) "  ${(loc.speed * 3.6f).roundToInt()}km/h" else ""
                    "${"%.4f".format(Locale.US, loc.latitude)}, ${"%.4f".format(Locale.US, loc.longitude)}  ±${loc.accuracy.roundToInt()}m$spd"
                } ?: "acquiring fix…"
            }
            "gnss" -> {
                if (!hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)) "needs location"
                else if (gnssTotal == 0) "scanning sky…"
                else "$gnssUsed used / $gnssTotal in view"
            }
            "sun" -> {
                if (!hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)) "needs location"
                else {
                    val loc = lastLocation
                    if (loc == null) "waiting for location…"
                    else when (val day = Sun.calculateDay(loc.latitude, loc.longitude)) {
                        is SunDay.AlwaysUp -> "midnight sun"
                        is SunDay.AlwaysDown -> "polar night"
                        is SunDay.Normal -> {
                            val fmt = SimpleDateFormat("HH:mm", Locale.US)
                            val mins = ((day.set.time - day.rise.time) / 60_000L).coerceAtLeast(0L)
                            "↑${fmt.format(day.rise)}  ↓${fmt.format(day.set)}  ${mins / 60}h${mins % 60}m"
                        }
                    }
                }
            }
            "today" -> {
                val stats = usage.todayScreenAndUnlocks()
                if (stats == null) "needs usage access"
                else "${shortDuration(stats.first)} screen-on  ${stats.second} unlocks"
            }
            "month" -> {
                val m = usage.monthDataTotals()
                if (m == null) "needs usage access"
                else "wifi ${formatBytes(m.first)}  mobile ${formatBytes(m.second)}"
            }
            "steps" -> {
                if (!hasPerm(Manifest.permission.ACTIVITY_RECOGNITION)) "needs activity permission"
                else stepsSinceBoot?.let { "${it.roundToInt()} since boot" } ?: "waiting for sensor…"
            }
            "ntf" -> {
                if (!NotifListener.isEnabled(context)) "needs notification access"
                else "${NotifListener.activeCount} active  ${NotifListener.todayTotalCount()} today"
            }
            else -> null
        }
    }

    private fun readKernelRelease(): String {
        val ver = readFileLocal("/proc/version")?.split(' ')?.getOrNull(2)
        return ver ?: System.getProperty("os.version") ?: "linux"
    }

    private fun readCpuSummary(): String {
        val cores = Runtime.getRuntime().availableProcessors()
        val freqs = (0 until cores).mapNotNull { i ->
            readFileLocal("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")?.trim()?.toLongOrNull()
        }
        val gov = readFileLocal("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor")?.trim()
        return if (freqs.isNotEmpty()) {
            val minMhz = freqs.min() / 1000
            val maxMhz = freqs.max() / 1000
            "${freqs.size}/$cores online  ${minMhz}..${maxMhz} MHz${if (gov != null) "  $gov" else ""}"
        } else {
            "$cores cores online"
        }
    }

    private fun readCores(shizukuReady: Boolean): String {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtMost(8)
        val freqs = (0 until cores).map { i ->
            val raw = readFileLocal("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
                ?: if (shizukuReady) shizuku.readFile("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq") else null
            val mhz = raw?.trim()?.toLongOrNull()?.div(1000)
            if (mhz != null) "${mhz}M" else "--"
        }
        return freqs.joinToString(" ")
    }

    private fun readVmSummary(): String {
        val lines = readFileLocal("/proc/meminfo")?.lines() ?: return "meminfo restricted"
        val map = lines.mapNotNull { line ->
            val p = line.split(':')
            if (p.size == 2) p[0].trim() to (p[1].trim().split(' ').firstOrNull()?.toLongOrNull() ?: 0L) * 1024L else null
        }.toMap()
        val cached = formatBytes(map["Cached"] ?: 0L)
        val active = formatBytes(map["Active"] ?: 0L)
        val dirty = formatBytes(map["Dirty"] ?: 0L)
        return "cached $cached  active $active  dirty $dirty"
    }

    private fun readSwapSummary(): String {
        val lines = readFileLocal("/proc/meminfo")?.lines() ?: return "0B / 0B"
        var total = 0L
        var free = 0L
        lines.forEach { l ->
            when {
                l.startsWith("SwapTotal:") -> total = (l.split(Regex("\\s+")).getOrNull(1)?.toLongOrNull() ?: 0L) * 1024L
                l.startsWith("SwapFree:") -> free = (l.split(Regex("\\s+")).getOrNull(1)?.toLongOrNull() ?: 0L) * 1024L
            }
        }
        val used = (total - free).coerceAtLeast(0L)
        return "${formatBytes(used)} / ${formatBytes(total)}"
    }

    private fun readThermalSummary(): String {
        val powerMgr = pm ?: return "nominal"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val st = when (powerMgr.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "nominal"
                PowerManager.THERMAL_STATUS_LIGHT -> "light"
                PowerManager.THERMAL_STATUS_MODERATE -> "moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
                PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
                else -> "unknown"
            }
            val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching { "  headroom ${(powerMgr.getThermalHeadroom(10) * 100).roundToInt()}%" }.getOrDefault("")
            } else ""
            return "$st$headroom"
        }
        return "nominal"
    }

    private fun readHardwareTemps(shizukuReady: Boolean): String {
        if (!shizukuReady) return "requires shizuku"
        val out = shizuku.exec("cat /sys/class/thermal/thermal_zone*/temp") ?: return "unavailable"
        val temps = out.lines()
            .mapNotNull { it.trim().toFloatOrNull() }
            .map { if (it > 1000f) it / 1000f else it }
            .filter { it in 5f..115f }
            .take(5)
            .map { "${"%.1f".format(Locale.US, it)}°C" }
        return if (temps.isEmpty()) "no readable zones" else temps.joinToString("  ")
    }

    private fun batteryIntent(): Intent? =
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    fun readBatteryLevel(): Int {
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (pct in 0..100) return pct
        val i = batteryIntent() ?: return 0
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        return if (lvl >= 0) (lvl * 100) / scale else 0
    }

    private fun readBatteryLine(): String {
        val i = batteryIntent()
        val pct = readBatteryLevel()
        val status = when (i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "not charging"
            else -> "unknown"
        }
        val tempC = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        val health = when (i?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "OVERHEAT"
            BatteryManager.BATTERY_HEALTH_DEAD -> "dead"
            BatteryManager.BATTERY_HEALTH_COLD -> "cold"
            else -> "ok"
        }
        return "$pct% $status  ${"%.1f".format(Locale.US, tempC)}°C  $health"
    }

    private fun readPowerLine(): String {
        val i = batteryIntent()
        val mv = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val ua = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        val ma = abs(ua) / 1000.0
        val watts = (mv / 1000.0) * (abs(ua) / 1_000_000.0)
        val plug = when (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }
        return "${"%.2f".format(Locale.US, mv / 1000.0)}V  ${ma.roundToInt()}mA  ${"%.1f".format(Locale.US, watts)}W  $plug"
    }

    private fun readChargeCounterLine(): String {
        val batMgr = bm ?: return "charge --"
        val uah = batMgr.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val mah = if (uah > 0) "${uah / 1000}mAh" else "--"
        val rem = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ms = batMgr.computeChargeTimeRemaining()
            if (ms > 0) "  full in ${shortDuration(ms)}" else ""
        } else ""
        return "charge $mah$rem"
    }

    private fun readPowerModes(): String {
        val saver = if (pm?.isPowerSaveMode == true) "saver" else "normal"
        val doze = if (pm?.isDeviceIdleMode == true) "  doze" else ""
        val dnd = when (nm?.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_NONE -> "  silent"
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "  priority"
            else -> ""
        }
        val ring = when (amAudio?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "mute"
            AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
            else -> "ring"
        }
        return "$saver$doze$dnd  $ring"
    }

    private fun readNetLine(): String {
        val now = SystemClock.elapsedRealtime()
        val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        val dt = (now - prevTrafficMs).coerceAtLeast(500L)
        lastRxRate = ((rx - prevTrafficRx).coerceAtLeast(0L) * 1000L) / dt
        lastTxRate = ((tx - prevTrafficTx).coerceAtLeast(0L) * 1000L) / dt
        prevTrafficRx = rx
        prevTrafficTx = tx
        prevTrafficMs = now

        val net = cm?.activeNetwork
        val caps = net?.let { cm?.getNetworkCapabilities(it) }
        val kind = when {
            caps == null -> "offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
        val vpn = if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) " +VPN" else ""
        return "$kind$vpn  ↓${formatBytes(lastRxRate)}/s ↑${formatBytes(lastTxRate)}/s"
    }

    @Suppress("DEPRECATION")
    private fun wifiInfoCompat(): WifiInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val caps = cm?.getNetworkCapabilities(cm?.activeNetwork)
            (caps?.transportInfo as? WifiInfo)?.let { return it }
        }
        return runCatching { wm?.connectionInfo }.getOrNull()
    }

    private fun readWifiLine(): String {
        if (wm?.isWifiEnabled != true) return "off"
        val info = wifiInfoCompat() ?: return "disconnected"
        if (info.networkId == -1 && info.rssi <= -120) return "not associated"
        val band = if (info.frequency >= 5925) "6GHz" else if (info.frequency >= 4900) "5GHz" else "2.4GHz"
        return "${info.rssi}dBm  ${info.linkSpeed}Mbps  $band"
    }

    @SuppressLint("MissingPermission")
    private fun readCellLine(): String {
        val telMgr = tm ?: return "no sim"
        val op = telMgr.networkOperatorName.ifBlank { "no sim" }
        if (!hasPerm(Manifest.permission.READ_PHONE_STATE)) return op
        val type = when (telMgr.dataNetworkType) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G"
            TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA -> "H+"
            else -> "Cell"
        }
        return "$op  $type"
    }

    private fun readIpLine(): String {
        val lp: LinkProperties = cm?.getLinkProperties(cm?.activeNetwork) ?: return "no active link"
        val ip = lp.linkAddresses.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
            ?: lp.linkAddresses.firstOrNull()?.address?.hostAddress
            ?: "?"
        val gw = lp.routes.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress
        return if (gw != null) "$ip  gw $gw" else ip
    }

    private fun readRadioFlags(): String {
        val air = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        val bt = btMgr?.adapter?.isEnabled == true
        val nfc = NfcAdapter.getDefaultAdapter(context)?.isEnabled == true
        val loc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lm?.isLocationEnabled == true else true
        return "air:${onOff(air)}  bt:${onOff(bt)}  nfc:${onOff(nfc)}  loc:${onOff(loc)}"
    }

    @SuppressLint("MissingPermission")
    private fun readRfMetrics(): String {
        if (!hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)) return "needs location"
        val cell = runCatching { tm?.allCellInfo?.firstOrNull { it.isRegistered } }.getOrNull() ?: return "no cell"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr) {
            val ss = cell.cellSignalStrength as? CellSignalStrengthNr
            return if (ss != null) "5G RSRP ${ss.ssRsrp}dBm  SINR ${ss.ssSinr}" else "5G"
        }
        return when (cell) {
            is CellInfoLte -> "LTE RSRP ${cell.cellSignalStrength.rsrp}dBm  RSRQ ${cell.cellSignalStrength.rsrq}"
            is CellInfoWcdma -> "3G ${cell.cellSignalStrength.dbm}dBm"
            is CellInfoGsm -> "2G ${cell.cellSignalStrength.dbm}dBm"
            else -> "signal active"
        }
    }

    @SuppressLint("MissingPermission")
    private fun readCellLinkType(): String {
        if (!hasPerm(Manifest.permission.READ_PHONE_STATE)) return "needs phone permission"
        val telMgr = tm ?: return "unavailable"
        return "data ${telMgr.dataNetworkType}  voice ${telMgr.voiceNetworkType}"
    }

    @SuppressLint("MissingPermission")
    private fun readServingCell(): String {
        if (!hasPerm(Manifest.permission.ACCESS_FINE_LOCATION)) return "needs location"
        val cell = runCatching { tm?.allCellInfo?.firstOrNull { it.isRegistered } }.getOrNull() ?: return "none"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr) {
            return "5G NR"
        }
        return when (cell) {
            is CellInfoLte -> "LTE PCI ${cell.cellIdentity.pci}  TAC ${cell.cellIdentity.tac}"
            else -> "registered"
        }
    }

    private fun readWifiSsid(): String {
        if (!hasPerm(Manifest.permission.ACCESS_FINE_LOCATION) && !hasPerm(Manifest.permission.NEARBY_WIFI_DEVICES)) {
            return "needs location / nearby wifi"
        }
        val info = wifiInfoCompat() ?: return "disconnected"
        val ssid = info.ssid?.trim('"')?.takeIf { it != "<unknown ssid>" } ?: "hidden"
        val std = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            when (info.wifiStandard) {
                6 -> "Wi-Fi 6"
                5 -> "Wi-Fi 5"
                4 -> "Wi-Fi 4"
                else -> "Wi-Fi"
            }
        } else "Wi-Fi"
        return "$ssid  ${info.frequency}MHz  $std"
    }

    @SuppressLint("MissingPermission")
    private fun readNearbyAps(): String {
        if (!hasPerm(Manifest.permission.ACCESS_FINE_LOCATION) && !hasPerm(Manifest.permission.NEARBY_WIFI_DEVICES)) {
            return "needs location / nearby wifi"
        }
        @Suppress("DEPRECATION")
        val list = runCatching { wm?.scanResults }.getOrNull() ?: return "0 nearby"
        val best = list.maxByOrNull { it.level }
        return if (best != null) "${list.size} nearby  best ${best.level}dBm" else "0 nearby"
    }

    private fun readDisplayLine(): String {
        val wmWin = context.getSystemService(WindowManager::class.java)
        val dm = context.resources.displayMetrics
        val (w, h, hz) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wmWin != null) {
            val bounds = wmWin.currentWindowMetrics.bounds
            val rate = context.display?.refreshRate ?: 60f
            Triple(bounds.width(), bounds.height(), rate.roundToInt())
        } else {
            Triple(dm.widthPixels, dm.heightPixels, 60)
        }
        val bright = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1)
        val pct = if (bright >= 0) "  ${(bright * 100) / 255}% br" else ""
        return "${w}x${h} @ ${hz}Hz  ${dm.densityDpi}dpi$pct"
    }

    private fun readAudioLine(): String {
        val audio = amAudio ?: return "audio unavailable"
        val med = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val medMax = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val ring = audio.getStreamVolume(AudioManager.STREAM_RING)
        val ringMax = audio.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
        val out = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull()?.let { d ->
            when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "BT"
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired"
                AudioDeviceInfo.TYPE_USB_HEADSET -> "USB"
                else -> "Speaker"
            }
        } ?: "Speaker"
        return "media $med/$medMax  ring $ring/$ringMax  $out"
    }

    @SuppressLint("MissingPermission")
    private fun readBluetoothLine(): String {
        val adapter: BluetoothAdapter = btMgr?.adapter ?: return "unavailable"
        if (!adapter.isEnabled) return "off"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasPerm(Manifest.permission.BLUETOOTH_CONNECT)) {
            return "needs bluetooth permission"
        }
        val paired = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()
        val active = paired.filter { dev ->
            runCatching {
                val m = dev.javaClass.getMethod("isConnected")
                m.invoke(dev) as? Boolean == true
            }.getOrDefault(false)
        }
        return if (active.isEmpty()) "${paired.size} paired · 0 active"
        else active.joinToString(", ") { dev: BluetoothDevice -> safeTextLine(dev.name ?: "BT", 20) }
    }

    private fun readDebugLine(): String {
        val dev = Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val adb = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        return "dev:${onOff(dev)}  adb:${onOff(adb)}"
    }

    private fun readFileLocal(path: String): String? = runCatching {
        File(path).takeIf { it.canRead() }?.readText()
    }.getOrNull()

    private fun onOff(v: Boolean): String = if (v) "on" else "off"

    private fun cardinal(deg: Float): String = when (((deg + 22.5f) / 45f).toInt() % 8) {
        0 -> "N"; 1 -> "NE"; 2 -> "E"; 3 -> "SE"
        4 -> "S"; 5 -> "SW"; 6 -> "W"; else -> "NW"
    }

    companion object {
        fun formatBytes(b: Long): String {
            val v = b.coerceAtLeast(0L).toDouble()
            return when {
                v >= 1024.0 * 1024.0 * 1024.0 -> "${"%.1f".format(Locale.US, v / (1024.0 * 1024.0 * 1024.0))}G"
                v >= 1024.0 * 1024.0 -> "${"%.1f".format(Locale.US, v / (1024.0 * 1024.0))}M"
                v >= 1024.0 -> "${(v / 1024.0).roundToInt()}K"
                else -> "${v.roundToInt()}B"
            }
        }

        fun formatDuration(ms: Long): String {
            val s = (ms.coerceAtLeast(0L)) / 1000L
            val d = s / 86400L
            val h = (s % 86400L) / 3600L
            val m = (s % 3600L) / 60L
            val sec = s % 60L
            return "%dd %02d:%02d:%02d".format(Locale.US, d, h, m, sec)
        }

        fun shortDuration(ms: Long): String {
            val m = (ms.coerceAtLeast(0L)) / 60_000L
            return if (m >= 60L) "${m / 60L}h${m % 60L}m" else "${m}m"
        }
    }
}

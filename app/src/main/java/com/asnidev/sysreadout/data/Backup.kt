package com.asnidev.sysreadout.data

import android.util.Base64
import com.asnidev.sysreadout.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Backup {
    data class ParsedBackup(
        val prefs: LauncherPrefs,
        val monitor: MonitorPrefs,
        val theme: Theme,
        val userPresets: List<Preset>,
        val history: Map<String, UsageRecord>,
        val fonts: List<Pair<CustomFontInfo, ByteArray>>,
    )

    fun exportJson(
        prefs: LauncherPrefs,
        monitor: MonitorPrefs,
        theme: Theme,
        userPresets: List<Preset>,
        history: Map<String, UsageRecord>,
        customFonts: List<CustomFontInfo>,
    ): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("appVersion", BuildConfig.VERSION_NAME)
        root.put("exportedAt", System.currentTimeMillis())

        val prefsObj = JSONObject().apply {
            put("pinned", JSONArray(prefs.pinned))
            put("hidden", JSONArray(prefs.hidden.toList()))
            put("renames", JSONObject(prefs.renames))
            put("showClock", prefs.showClock)
            put("showDate", prefs.showDate)
            put("showLog", prefs.showLog)
            put("entryStyle", prefs.entryStyle.name)
            put("hAlign", prefs.hAlign.name)
            put("vAlign", prefs.vAlign.name)
            put("swipeLeft", prefs.swipeLeft.encode())
            put("swipeRight", prefs.swipeRight.encode())
            put("doubleTapLock", prefs.doubleTapLock)
            put("autoKeyboard", prefs.autoKeyboard)
            put("autoLaunch", prefs.autoLaunch)
            put("searchContacts", prefs.searchContacts)
            put("contactAction", prefs.contactAction.name)
            put("webSearch", prefs.webSearch)
            put("appShortcuts", prefs.appShortcuts)
            put("sortByHistory", prefs.sortByHistory)
            put("logRows", JSONArray(prefs.logRows))
            put("logIntervalSec", prefs.logIntervalSec)
            put("showStream", prefs.showStream)
            put("streamTimestamps", prefs.streamTimestamps)
            put("showBanner", prefs.showBanner)
            put("banner", prefs.banner)
            put("bannerAlign", prefs.bannerAlign.name)
            put("oled", prefs.oled)
            put("logLayout", prefs.logLayout.name)
            put("feedNewestAtTop", prefs.feedNewestAtTop)
        }

        val monitorObj = JSONObject().apply {
            put("shizuku", monitor.shizuku)
            put("procs", monitor.procs)
            put("procSort", monitor.procSort.name)
            put("procRows", monitor.procRows)
            put("appsOnly", monitor.appsOnly)
            put("conns", monitor.conns)
            put("connRows", monitor.connRows)
            put("resolveHosts", monitor.resolveHosts)
            put("screenTime", monitor.screenTime)
            put("screenRows", monitor.screenRows)
            put("traffic", monitor.traffic)
            put("trafficRows", monitor.trafficRows)
            put("wakelocks", monitor.wakelocks)
            put("wakeRows", monitor.wakeRows)
            put("dnsVpn", monitor.dnsVpn)
            put("evDns", monitor.evDns)
            put("evLogcat", monitor.evLogcat)
            put("logcatWarnings", monitor.logcatWarnings)
            put("evNotif", monitor.evNotif)
            put("notifTitles", monitor.notifTitles)
            put("notifTable", monitor.notifTable)
            put("notifRows", monitor.notifRows)
            put("battery", monitor.battery)
            put("batteryRows", monitor.batteryRows)
            put("evApps", monitor.evApps)
            put("evServices", monitor.evServices)
            put("evScreen", monitor.evScreen)
            put("evProcs", monitor.evProcs)
            put("evConns", monitor.evConns)
            put("evSystem", monitor.evSystem)
            put("intervalSec", monitor.intervalSec)
        }

        val settings = JSONObject().apply {
            put("prefs", prefsObj)
            put("monitor", monitorObj)
            put("theme", theme.toJson())
            put("userPresets", JSONArray(presetsToJson(userPresets)))
            put("history", JSONObject(LaunchHistory.toJson(history)))
        }
        root.put("settings", settings)

        val fontsArr = JSONArray()
        customFonts.forEach { f ->
            val file = File(f.path)
            if (file.exists() && file.length() <= 8L * 1024L * 1024L) {
                val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                fontsArr.put(JSONObject().apply {
                    put("id", f.id)
                    put("name", f.name)
                    put("data", b64)
                })
            }
        }
        root.put("fonts", fontsArr)
        return root.toString(2)
    }

    fun parseJson(raw: String): Result<ParsedBackup> = runCatching {
        val root = JSONObject(raw)
        val settings = root.optJSONObject("settings") ?: root
        val pObj = settings.optJSONObject("prefs") ?: JSONObject()
        val mObj = settings.optJSONObject("monitor") ?: JSONObject()

        fun strList(o: JSONObject, key: String, def: List<String>): List<String> {
            val arr = o.optJSONArray(key) ?: return def
            return List(arr.length()) { arr.getString(it) }
        }
        fun strMap(o: JSONObject, key: String): Map<String, String> {
            val mapObj = o.optJSONObject(key) ?: return emptyMap()
            return buildMap {
                mapObj.keys().forEach { k -> put(k, mapObj.getString(k)) }
            }
        }

        val d = LauncherPrefs()
        val prefs = LauncherPrefs(
            pinned = strList(pObj, "pinned", d.pinned),
            hidden = strList(pObj, "hidden", emptyList()).toSet(),
            renames = strMap(pObj, "renames"),
            showClock = pObj.optBoolean("showClock", d.showClock),
            showDate = pObj.optBoolean("showDate", d.showDate),
            showLog = pObj.optBoolean("showLog", d.showLog),
            entryStyle = runCatching { EntryStyle.valueOf(pObj.optString("entryStyle", d.entryStyle.name)) }.getOrDefault(d.entryStyle),
            hAlign = runCatching { HAlign.valueOf(pObj.optString("hAlign", d.hAlign.name)) }.getOrDefault(d.hAlign),
            vAlign = runCatching { VAlign.valueOf(pObj.optString("vAlign", d.vAlign.name)) }.getOrDefault(d.vAlign),
            swipeLeft = Gesture.decode(pObj.optString("swipeLeft").takeIf { it.isNotBlank() && it != "null" }),
            swipeRight = Gesture.decode(pObj.optString("swipeRight").takeIf { it.isNotBlank() && it != "null" }),
            doubleTapLock = pObj.optBoolean("doubleTapLock", d.doubleTapLock),
            autoKeyboard = pObj.optBoolean("autoKeyboard", d.autoKeyboard),
            autoLaunch = pObj.optBoolean("autoLaunch", d.autoLaunch),
            searchContacts = pObj.optBoolean("searchContacts", d.searchContacts),
            contactAction = runCatching { ContactAction.valueOf(pObj.optString("contactAction", d.contactAction.name)) }.getOrDefault(d.contactAction),
            webSearch = pObj.optBoolean("webSearch", d.webSearch),
            appShortcuts = pObj.optBoolean("appShortcuts", d.appShortcuts),
            sortByHistory = pObj.optBoolean("sortByHistory", d.sortByHistory),
            logRows = strList(pObj, "logRows", d.logRows),
            logIntervalSec = pObj.optInt("logIntervalSec", d.logIntervalSec).let { if (it in LOG_INTERVALS) it else d.logIntervalSec },
            showStream = pObj.optBoolean("showStream", d.showStream),
            streamTimestamps = pObj.optBoolean("streamTimestamps", d.streamTimestamps),
            showBanner = pObj.optBoolean("showBanner", d.showBanner),
            banner = pObj.optString("banner", d.banner),
            bannerAlign = runCatching { HAlign.valueOf(pObj.optString("bannerAlign", d.bannerAlign.name)) }.getOrDefault(d.bannerAlign),
            oled = pObj.optBoolean("oled", d.oled),
            logLayout = runCatching { LogLayout.valueOf(pObj.optString("logLayout", d.logLayout.name)) }.getOrDefault(d.logLayout),
            feedNewestAtTop = pObj.optBoolean("feedNewestAtTop", d.feedNewestAtTop),
        )

        val md = MonitorPrefs()
        val monitor = MonitorPrefs(
            shizuku = mObj.optBoolean("shizuku", md.shizuku),
            procs = mObj.optBoolean("procs", md.procs),
            procSort = runCatching { ProcSort.valueOf(mObj.optString("procSort", md.procSort.name)) }.getOrDefault(md.procSort),
            procRows = mObj.optInt("procRows", md.procRows).coerceIn(1, MAX_MONITOR_ROWS),
            appsOnly = mObj.optBoolean("appsOnly", md.appsOnly),
            conns = mObj.optBoolean("conns", md.conns),
            connRows = mObj.optInt("connRows", md.connRows).coerceIn(1, MAX_MONITOR_ROWS),
            resolveHosts = mObj.optBoolean("resolveHosts", md.resolveHosts),
            screenTime = mObj.optBoolean("screenTime", md.screenTime),
            screenRows = mObj.optInt("screenRows", md.screenRows).coerceIn(1, MAX_MONITOR_ROWS),
            traffic = mObj.optBoolean("traffic", md.traffic),
            trafficRows = mObj.optInt("trafficRows", md.trafficRows).coerceIn(1, MAX_MONITOR_ROWS),
            wakelocks = mObj.optBoolean("wakelocks", md.wakelocks),
            wakeRows = mObj.optInt("wakeRows", md.wakeRows).coerceIn(1, MAX_MONITOR_ROWS),
            dnsVpn = mObj.optBoolean("dnsVpn", md.dnsVpn),
            evDns = mObj.optBoolean("evDns", md.evDns),
            evLogcat = mObj.optBoolean("evLogcat", md.evLogcat),
            logcatWarnings = mObj.optBoolean("logcatWarnings", md.logcatWarnings),
            evNotif = mObj.optBoolean("evNotif", md.evNotif),
            notifTitles = mObj.optBoolean("notifTitles", md.notifTitles),
            notifTable = mObj.optBoolean("notifTable", md.notifTable),
            notifRows = mObj.optInt("notifRows", md.notifRows).coerceIn(1, MAX_MONITOR_ROWS),
            battery = mObj.optBoolean("battery", md.battery),
            batteryRows = mObj.optInt("batteryRows", md.batteryRows).coerceIn(1, MAX_MONITOR_ROWS),
            evApps = mObj.optBoolean("evApps", md.evApps),
            evServices = mObj.optBoolean("evServices", md.evServices),
            evScreen = mObj.optBoolean("evScreen", md.evScreen),
            evProcs = mObj.optBoolean("evProcs", md.evProcs),
            evConns = mObj.optBoolean("evConns", md.evConns),
            evSystem = mObj.optBoolean("evSystem", md.evSystem),
            intervalSec = mObj.optInt("intervalSec", md.intervalSec).let { if (it in MONITOR_INTERVALS) it else md.intervalSec },
        )

        val theme = Theme.fromJson(settings.optJSONObject("theme"))
        val presets = presetsFromJson(settings.optJSONArray("userPresets")?.toString())
        val history = LaunchHistory.fromJson(settings.optJSONObject("history")?.toString())

        val fontsArr = root.optJSONArray("fonts") ?: JSONArray()
        val fonts = buildList {
            for (i in 0 until fontsArr.length()) {
                val fo = fontsArr.optJSONObject(i) ?: continue
                val id = fo.optString("id")
                val name = fo.optString("name", id)
                val b64 = fo.optString("data")
                if (id.isNotBlank() && b64.isNotBlank()) {
                    val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                    if (bytes != null && bytes.size <= 8 * 1024 * 1024) {
                        add(CustomFontInfo(id, name, "") to bytes)
                    }
                }
            }
        }
        ParsedBackup(prefs, monitor, theme, presets, history, fonts)
    }
}

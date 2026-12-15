package com.asnidev.sysreadout.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.asnidev.sysreadout.log.ProbeCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sysreadout_prefs")

data class CustomFontInfo(val id: String, val name: String, val path: String)

class SettingsStore(private val context: Context) {

    private object Keys {
        val PINNED = stringPreferencesKey("pinned")
        val HIDDEN = stringPreferencesKey("hidden")
        val RENAMES = stringPreferencesKey("renames")
        val SHOW_CLOCK = booleanPreferencesKey("show_clock")
        val SHOW_DATE = booleanPreferencesKey("show_date")
        val SHOW_LOG = booleanPreferencesKey("show_log")
        val ENTRY_STYLE = stringPreferencesKey("entry_style")
        val H_ALIGN = stringPreferencesKey("h_align")
        val V_ALIGN = stringPreferencesKey("v_align")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        val DOUBLE_TAP_LOCK = booleanPreferencesKey("double_tap_lock")
        val AUTO_KEYBOARD = booleanPreferencesKey("auto_keyboard")
        val AUTO_LAUNCH = booleanPreferencesKey("auto_launch")
        val SEARCH_CONTACTS = booleanPreferencesKey("search_contacts")
        val CONTACT_ACTION = stringPreferencesKey("contact_action")
        val HIDDEN_CONTACTS = stringPreferencesKey("hidden_contacts")
        val WEB_SEARCH = booleanPreferencesKey("web_search")
        val APP_SHORTCUTS = booleanPreferencesKey("app_shortcuts")
        val SORT_BY_HISTORY = booleanPreferencesKey("sort_by_history")
        val LOG_ROWS = stringPreferencesKey("log_rows")
        val LOG_INTERVAL = intPreferencesKey("log_interval")
        val SHOW_STREAM = booleanPreferencesKey("show_stream")
        val STREAM_TIMESTAMPS = booleanPreferencesKey("stream_timestamps")
        val SHOW_BANNER = booleanPreferencesKey("show_banner")
        val BANNER = stringPreferencesKey("banner")
        val BANNER_ALIGN = stringPreferencesKey("banner_align")
        val LOCK_MODE = stringPreferencesKey("lock_mode")
        val SNAPSHOT_PRIVATE = booleanPreferencesKey("snapshot_private")
        val OLED = booleanPreferencesKey("oled")
        val LOG_LAYOUT = stringPreferencesKey("log_layout")
        val FEED_NEWEST_TOP = booleanPreferencesKey("feed_newest_top")

        val THEME_JSON = stringPreferencesKey("theme_json")
        val USER_PRESETS = stringPreferencesKey("user_presets")
        val HISTORY_JSON = stringPreferencesKey("history_json")
        val CUSTOM_FONTS = stringPreferencesKey("custom_fonts")
        val MONITOR_JSON = stringPreferencesKey("monitor_json")
        val LOCK_IMAGE_PATH = stringPreferencesKey("lock_image_path")
    }

    val prefsFlow: Flow<LauncherPrefs> = context.dataStore.data.map { p -> mapPrefs(p) }
    val monitorFlow: Flow<MonitorPrefs> = context.dataStore.data.map { p -> parseMonitor(p[Keys.MONITOR_JSON]) }
    val themeFlow: Flow<Theme> = context.dataStore.data.map { p ->
        val raw = p[Keys.THEME_JSON]
        if (raw.isNullOrBlank()) Theme.DEFAULT else runCatching { Theme.fromJson(JSONObject(raw)) }.getOrDefault(Theme.DEFAULT)
    }
    val userPresetsFlow: Flow<List<Preset>> = context.dataStore.data.map { p -> presetsFromJson(p[Keys.USER_PRESETS]) }
    val historyFlow: Flow<Map<String, UsageRecord>> = context.dataStore.data.map { p -> LaunchHistory.fromJson(p[Keys.HISTORY_JSON]) }
    val customFontsFlow: Flow<List<CustomFontInfo>> = context.dataStore.data.map { p -> parseFonts(p[Keys.CUSTOM_FONTS]) }
    val lockImagePathFlow: Flow<String?> = context.dataStore.data.map { p -> p[Keys.LOCK_IMAGE_PATH] }

    suspend fun updatePrefs(transform: (LauncherPrefs) -> LauncherPrefs) {
        context.dataStore.edit { p ->
            val next = transform(mapPrefs(p))
            writePrefs(p, next)
        }
    }

    suspend fun updateMonitor(transform: (MonitorPrefs) -> MonitorPrefs) {
        context.dataStore.edit { p ->
            val next = transform(parseMonitor(p[Keys.MONITOR_JSON]))
            p[Keys.MONITOR_JSON] = encodeMonitor(next).toString()
        }
    }

    suspend fun updateTheme(transform: (Theme) -> Theme) {
        context.dataStore.edit { p ->
            val raw = p[Keys.THEME_JSON]
            val cur = if (raw.isNullOrBlank()) Theme.DEFAULT else runCatching { Theme.fromJson(JSONObject(raw)) }.getOrDefault(Theme.DEFAULT)
            p[Keys.THEME_JSON] = transform(cur).toJson().toString()
        }
    }

    suspend fun updatePresets(transform: (List<Preset>) -> List<Preset>) {
        context.dataStore.edit { p ->
            p[Keys.USER_PRESETS] = presetsToJson(transform(presetsFromJson(p[Keys.USER_PRESETS])))
        }
    }

    suspend fun updateHistory(transform: (Map<String, UsageRecord>) -> Map<String, UsageRecord>) {
        context.dataStore.edit { p ->
            p[Keys.HISTORY_JSON] = LaunchHistory.toJson(transform(LaunchHistory.fromJson(p[Keys.HISTORY_JSON])))
        }
    }

    suspend fun importFontFromUri(uri: Uri, displayName: String): CustomFontInfo? {
        val dir = File(context.filesDir, "fonts").apply { mkdirs() }
        val id = "custom-${System.currentTimeMillis()}"
        val ext = if (displayName.endsWith(".otf", true)) "otf" else "ttf"
        val dest = File(dir, "$id.$ext")
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > 8 * 1024 * 1024 || bytes.isEmpty()) return null
                dest.writeBytes(bytes)
            } ?: return null
            true
        }.getOrDefault(false)
        if (!ok) return null
        val cleanName = displayName.substringBeforeLast('.').ifBlank { id }
        val info = CustomFontInfo(id, cleanName, dest.absolutePath)
        context.dataStore.edit { p ->
            val list = parseFonts(p[Keys.CUSTOM_FONTS]) + info
            p[Keys.CUSTOM_FONTS] = encodeFonts(list)
        }
        return info
    }

    suspend fun saveCustomFontBytes(info: CustomFontInfo, bytes: ByteArray): CustomFontInfo? {
        if (bytes.isEmpty() || bytes.size > 8 * 1024 * 1024) return null
        val dir = File(context.filesDir, "fonts").apply { mkdirs() }
        val dest = File(dir, "${info.id}.ttf")
        dest.writeBytes(bytes)
        val stored = info.copy(path = dest.absolutePath)
        context.dataStore.edit { p ->
            val list = parseFonts(p[Keys.CUSTOM_FONTS]).filter { it.id != stored.id } + stored
            p[Keys.CUSTOM_FONTS] = encodeFonts(list)
        }
        return stored
    }

    suspend fun deleteCustomFont(id: String) {
        val cur = customFontsFlow.first()
        cur.find { it.id == id }?.let { runCatching { File(it.path).delete() } }
        context.dataStore.edit { p ->
            val next = parseFonts(p[Keys.CUSTOM_FONTS]).filter { it.id != id }
            p[Keys.CUSTOM_FONTS] = encodeFonts(next)
        }
        updateTheme { it.replacingFont(id, "system-mono") }
        updatePresets { list -> list.map { it.copy(theme = it.theme.replacingFont(id, "system-mono")) } }
    }

    suspend fun saveLockWallpaper(uri: Uri?): String? {
        val dest = File(context.filesDir, "lock_wallpaper")
        if (uri == null) {
            runCatching { dest.delete() }
            context.dataStore.edit { it.remove(Keys.LOCK_IMAGE_PATH) }
            return null
        }
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.isEmpty() || bytes.size > 16 * 1024 * 1024) return null
                dest.writeBytes(bytes)
            } ?: return null
            true
        }.getOrDefault(false)
        if (!ok) return null
        context.dataStore.edit { it[Keys.LOCK_IMAGE_PATH] = dest.absolutePath }
        return dest.absolutePath
    }

    private fun mapPrefs(p: Preferences): LauncherPrefs {
        fun listFrom(key: Preferences.Key<String>, def: List<String>): List<String> {
            val raw = p[key] ?: return def
            return runCatching {
                val arr = JSONArray(raw)
                List(arr.length()) { arr.getString(it) }
            }.getOrDefault(def)
        }
        fun mapFrom(key: Preferences.Key<String>): Map<String, String> {
            val raw = p[key] ?: return emptyMap()
            return runCatching {
                val obj = JSONObject(raw)
                buildMap {
                    obj.keys().forEach { k -> put(k, obj.getString(k)) }
                }
            }.getOrDefault(emptyMap())
        }
        return LauncherPrefs(
            pinned = listFrom(Keys.PINNED, emptyList()),
            hidden = listFrom(Keys.HIDDEN, emptyList()).toSet(),
            renames = mapFrom(Keys.RENAMES),
            showClock = p[Keys.SHOW_CLOCK] ?: true,
            showDate = p[Keys.SHOW_DATE] ?: true,
            showLog = p[Keys.SHOW_LOG] ?: true,
            entryStyle = p[Keys.ENTRY_STYLE]?.let { runCatching { EntryStyle.valueOf(it) }.getOrNull() } ?: EntryStyle.FROSTED,
            hAlign = p[Keys.H_ALIGN]?.let { runCatching { HAlign.valueOf(it) }.getOrNull() } ?: HAlign.START,
            vAlign = p[Keys.V_ALIGN]?.let { runCatching { VAlign.valueOf(it) }.getOrNull() } ?: VAlign.CENTER,
            swipeLeft = p[Keys.SWIPE_LEFT]?.let(Gesture::decode) ?: Gesture.Action(GestureAction.CAMERA),
            swipeRight = p[Keys.SWIPE_RIGHT]?.let(Gesture::decode) ?: Gesture.Action(GestureAction.DIALER),
            doubleTapLock = p[Keys.DOUBLE_TAP_LOCK] ?: true,
            autoKeyboard = p[Keys.AUTO_KEYBOARD] ?: true,
            autoLaunch = p[Keys.AUTO_LAUNCH] ?: true,
            searchContacts = p[Keys.SEARCH_CONTACTS] ?: false,
            contactAction = p[Keys.CONTACT_ACTION]?.let { runCatching { ContactAction.valueOf(it) }.getOrNull() } ?: ContactAction.OPEN,
            hiddenContacts = listFrom(Keys.HIDDEN_CONTACTS, emptyList()).toSet(),
            webSearch = p[Keys.WEB_SEARCH] ?: false,
            appShortcuts = p[Keys.APP_SHORTCUTS] ?: false,
            sortByHistory = p[Keys.SORT_BY_HISTORY] ?: true,
            logRows = listFrom(Keys.LOG_ROWS, ProbeCatalog.DEFAULT_IDS),
            logIntervalSec = p[Keys.LOG_INTERVAL] ?: 2,
            showStream = p[Keys.SHOW_STREAM] ?: true,
            streamTimestamps = p[Keys.STREAM_TIMESTAMPS] ?: false,
            showBanner = p[Keys.SHOW_BANNER] ?: true,
            banner = p[Keys.BANNER] ?: DEFAULT_BANNER,
            bannerAlign = p[Keys.BANNER_ALIGN]?.let { runCatching { HAlign.valueOf(it) }.getOrNull() } ?: HAlign.CENTER,
            lockMode = p[Keys.LOCK_MODE]?.let { runCatching { LockMode.valueOf(it) }.getOrNull() } ?: LockMode.SNAPSHOT,
            snapshotPrivate = p[Keys.SNAPSHOT_PRIVATE] ?: true,
            oled = p[Keys.OLED] ?: false,
            logLayout = p[Keys.LOG_LAYOUT]?.let { runCatching { LogLayout.valueOf(it) }.getOrNull() } ?: LogLayout.CLASSIC,
            feedNewestAtTop = p[Keys.FEED_NEWEST_TOP] ?: true,
        )
    }

    private fun writePrefs(p: androidx.datastore.preferences.core.MutablePreferences, v: LauncherPrefs) {
        p[Keys.PINNED] = JSONArray(v.pinned).toString()
        p[Keys.HIDDEN] = JSONArray(v.hidden.toList()).toString()
        p[Keys.RENAMES] = JSONObject(v.renames).toString()
        p[Keys.SHOW_CLOCK] = v.showClock
        p[Keys.SHOW_DATE] = v.showDate
        p[Keys.SHOW_LOG] = v.showLog
        p[Keys.ENTRY_STYLE] = v.entryStyle.name
        p[Keys.H_ALIGN] = v.hAlign.name
        p[Keys.V_ALIGN] = v.vAlign.name
        val leftEnc = v.swipeLeft.encode()
        if (leftEnc == null) p.remove(Keys.SWIPE_LEFT) else p[Keys.SWIPE_LEFT] = leftEnc
        val rightEnc = v.swipeRight.encode()
        if (rightEnc == null) p.remove(Keys.SWIPE_RIGHT) else p[Keys.SWIPE_RIGHT] = rightEnc
        p[Keys.DOUBLE_TAP_LOCK] = v.doubleTapLock
        p[Keys.AUTO_KEYBOARD] = v.autoKeyboard
        p[Keys.AUTO_LAUNCH] = v.autoLaunch
        p[Keys.SEARCH_CONTACTS] = v.searchContacts
        p[Keys.CONTACT_ACTION] = v.contactAction.name
        p[Keys.HIDDEN_CONTACTS] = JSONArray(v.hiddenContacts.toList()).toString()
        p[Keys.WEB_SEARCH] = v.webSearch
        p[Keys.APP_SHORTCUTS] = v.appShortcuts
        p[Keys.SORT_BY_HISTORY] = v.sortByHistory
        p[Keys.LOG_ROWS] = JSONArray(v.logRows).toString()
        p[Keys.LOG_INTERVAL] = v.logIntervalSec
        p[Keys.SHOW_STREAM] = v.showStream
        p[Keys.STREAM_TIMESTAMPS] = v.streamTimestamps
        p[Keys.SHOW_BANNER] = v.showBanner
        p[Keys.BANNER] = v.banner
        p[Keys.BANNER_ALIGN] = v.bannerAlign.name
        p[Keys.LOCK_MODE] = v.lockMode.name
        p[Keys.SNAPSHOT_PRIVATE] = v.snapshotPrivate
        p[Keys.OLED] = v.oled
        p[Keys.LOG_LAYOUT] = v.logLayout.name
        p[Keys.FEED_NEWEST_TOP] = v.feedNewestAtTop
    }

    private fun parseMonitor(raw: String?): MonitorPrefs {
        if (raw.isNullOrBlank()) return MonitorPrefs()
        return runCatching {
            val o = JSONObject(raw)
            val d = MonitorPrefs()
            MonitorPrefs(
                shizuku = o.optBoolean("shizuku", d.shizuku),
                shizukuTip = o.optBoolean("shizukuTip", d.shizukuTip),
                procs = o.optBoolean("procs", d.procs),
                procSort = runCatching { ProcSort.valueOf(o.optString("procSort", d.procSort.name)) }.getOrDefault(d.procSort),
                procRows = o.optInt("procRows", d.procRows).coerceIn(1, MAX_MONITOR_ROWS),
                appsOnly = o.optBoolean("appsOnly", d.appsOnly),
                conns = o.optBoolean("conns", d.conns),
                connRows = o.optInt("connRows", d.connRows).coerceIn(1, MAX_MONITOR_ROWS),
                resolveHosts = o.optBoolean("resolveHosts", d.resolveHosts),
                screenTime = o.optBoolean("screenTime", d.screenTime),
                screenRows = o.optInt("screenRows", d.screenRows).coerceIn(1, MAX_MONITOR_ROWS),
                traffic = o.optBoolean("traffic", d.traffic),
                trafficRows = o.optInt("trafficRows", d.trafficRows).coerceIn(1, MAX_MONITOR_ROWS),
                wakelocks = o.optBoolean("wakelocks", d.wakelocks),
                wakeRows = o.optInt("wakeRows", d.wakeRows).coerceIn(1, MAX_MONITOR_ROWS),
                dnsVpn = o.optBoolean("dnsVpn", d.dnsVpn),
                evDns = o.optBoolean("evDns", d.evDns),
                evLogcat = o.optBoolean("evLogcat", d.evLogcat),
                logcatWarnings = o.optBoolean("logcatWarnings", d.logcatWarnings),
                evNotif = o.optBoolean("evNotif", d.evNotif),
                notifTitles = o.optBoolean("notifTitles", d.notifTitles),
                notifTable = o.optBoolean("notifTable", d.notifTable),
                notifRows = o.optInt("notifRows", d.notifRows).coerceIn(1, MAX_MONITOR_ROWS),
                battery = o.optBoolean("battery", d.battery),
                batteryRows = o.optInt("batteryRows", d.batteryRows).coerceIn(1, MAX_MONITOR_ROWS),
                evApps = o.optBoolean("evApps", d.evApps),
                evServices = o.optBoolean("evServices", d.evServices),
                evScreen = o.optBoolean("evScreen", d.evScreen),
                evProcs = o.optBoolean("evProcs", d.evProcs),
                evConns = o.optBoolean("evConns", d.evConns),
                evSystem = o.optBoolean("evSystem", d.evSystem),
                intervalSec = o.optInt("intervalSec", d.intervalSec).let { if (it in MONITOR_INTERVALS) it else d.intervalSec },
            )
        }.getOrDefault(MonitorPrefs())
    }

    private fun encodeMonitor(m: MonitorPrefs): JSONObject = JSONObject().apply {
        put("shizuku", m.shizuku)
        put("shizukuTip", m.shizukuTip)
        put("procs", m.procs)
        put("procSort", m.procSort.name)
        put("procRows", m.procRows)
        put("appsOnly", m.appsOnly)
        put("conns", m.conns)
        put("connRows", m.connRows)
        put("resolveHosts", m.resolveHosts)
        put("screenTime", m.screenTime)
        put("screenRows", m.screenRows)
        put("traffic", m.traffic)
        put("trafficRows", m.trafficRows)
        put("wakelocks", m.wakelocks)
        put("wakeRows", m.wakeRows)
        put("dnsVpn", m.dnsVpn)
        put("evDns", m.evDns)
        put("evLogcat", m.evLogcat)
        put("logcatWarnings", m.logcatWarnings)
        put("evNotif", m.evNotif)
        put("notifTitles", m.notifTitles)
        put("notifTable", m.notifTable)
        put("notifRows", m.notifRows)
        put("battery", m.battery)
        put("batteryRows", m.batteryRows)
        put("evApps", m.evApps)
        put("evServices", m.evServices)
        put("evScreen", m.evScreen)
        put("evProcs", m.evProcs)
        put("evConns", m.evConns)
        put("evSystem", m.evSystem)
        put("intervalSec", m.intervalSec)
    }

    private fun parseFonts(raw: String?): List<CustomFontInfo> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    val path = o.optString("path")
                    if (id.isNotBlank() && path.isNotBlank() && File(path).exists()) {
                        add(CustomFontInfo(id, name.ifBlank { id }, path))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeFonts(list: List<CustomFontInfo>): String = JSONArray().apply {
        list.forEach { f ->
            put(JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("path", f.path)
            })
        }
    }.toString()
}

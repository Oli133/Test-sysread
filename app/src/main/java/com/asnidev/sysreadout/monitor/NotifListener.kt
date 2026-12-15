package com.asnidev.sysreadout.monitor

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.asnidev.sysreadout.log.safeTextLine
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

data class NotifEvent(val timeMs: Long, val pkg: String, val title: String)
data class NotifStat(val pkg: String, val count: Int)

class NotifListener : NotificationListenerService() {
    override fun onListenerConnected() {
        connected = true
        refreshActive(runCatching { activeNotifications }.getOrNull())
    }

    override fun onListenerDisconnected() {
        connected = false
        activeCount = 0
        activeMedia = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        rollDayIfNeeded()
        todayTotal++
        todayByPkg[sbn.packageName] = (todayByPkg[sbn.packageName] ?: 0) + 1
        val title = safeTextLine(sbn.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), 80)
        recentEvents.add(NotifEvent(sbn.postTime, sbn.packageName, title))
        while (recentEvents.size > 40) recentEvents.removeAt(0)
        refreshActive(runCatching { activeNotifications }.getOrNull())
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshActive(runCatching { activeNotifications }.getOrNull())
    }

    private fun refreshActive(list: Array<StatusBarNotification>?) {
        activeCount = list?.count { !it.isOngoing && it.packageName != packageName } ?: 0
        activeMedia = runCatching {
            val msm = getSystemService(MediaSessionManager::class.java)
            val comp = ComponentName(this, NotifListener::class.java)
            val ctrl = msm.getActiveSessions(comp).firstOrNull { c ->
                c.playbackState?.state == PlaybackState.STATE_PLAYING
            }
            if (ctrl != null) {
                val meta = ctrl.metadata
                val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
                val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
                val pkg = ctrl.packageName.substringAfterLast('.')
                val desc = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ")
                if (desc.isNotBlank()) safeTextLine("$pkg: $desc", 70) else pkg
            } else null
        }.getOrNull()
    }

    companion object {
        @Volatile var connected: Boolean = false
            private set
        @Volatile var activeCount: Int = 0
            private set
        @Volatile var activeMedia: String? = null
            private set
        @Volatile private var todayTotal: Int = 0
        @Volatile private var dayStamp: Int = dayOfYear()
        private val todayByPkg = ConcurrentHashMap<String, Int>()
        private val recentEvents = CopyOnWriteArrayList<NotifEvent>()
        private var lastReadEventTime = 0L

        private fun dayOfYear(): Int = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        private fun rollDayIfNeeded() {
            val d = dayOfYear()
            if (d != dayStamp) {
                dayStamp = d
                todayTotal = 0
                todayByPkg.clear()
            }
        }

        fun isEnabled(context: Context): Boolean {
            if (connected) return true
            val flat = ComponentName(context, NotifListener::class.java).flattenToString()
            val list = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            return list.split(':').any { it.equals(flat, ignoreCase = true) }
        }

        fun todayTotalCount(): Int {
            rollDayIfNeeded()
            return todayTotal
        }

        fun topToday(limit: Int): List<NotifStat> {
            rollDayIfNeeded()
            return todayByPkg.entries
                .sortedByDescending { it.value }
                .take(limit)
                .map { NotifStat(it.key, it.value) }
        }

        fun drainEvents(): List<NotifEvent> {
            val fresh = recentEvents.filter { it.timeMs > lastReadEventTime }
            fresh.maxOfOrNull { it.timeMs }?.let { lastReadEventTime = it }
            return fresh
        }
    }
}

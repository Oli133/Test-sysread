package com.asnidev.sysreadout.data

enum class GestureAction(val title: String) {
    DRAWER("app drawer"),
    NOTIFICATIONS("notifications"),
    QUICK_SETTINGS("quick settings"),
    LOCK("lock screen"),
    LAUNCHER_SETTINGS("sysreadout settings"),
    FLASHLIGHT("flashlight on/off"),
    CAMERA("camera"),
    DIALER("phone dialer"),
    ALARMS("alarms"),
    CALENDAR("calendar"),
}

sealed interface Gesture {
    data object None : Gesture
    data class App(val appKey: String) : Gesture
    data class Action(val action: GestureAction) : Gesture

    fun encode(): String? = when (this) {
        None -> null
        is App -> appKey
        is Action -> "action:${action.name}"
    }

    companion object {
        fun decode(raw: String?): Gesture {
            if (raw.isNullOrBlank()) return None
            if (raw.startsWith("action:")) {
                val name = raw.removePrefix("action:")
                val act = runCatching { GestureAction.valueOf(name) }.getOrNull()
                return if (act != null) Action(act) else None
            }
            return App(raw)
        }
    }
}

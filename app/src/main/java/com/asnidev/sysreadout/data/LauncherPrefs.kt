package com.asnidev.sysreadout.data

import com.asnidev.sysreadout.log.ProbeCatalog

enum class EntryStyle { FROSTED, HIGHLIGHT, INVERTED, BARE }
enum class HAlign { START, CENTER, END }
enum class VAlign { TOP, CENTER, BOTTOM }
enum class LogLayout { CLASSIC, FEED }
enum class LockMode { OFF, IMAGE, SNAPSHOT }
enum class ContactAction { OPEN, CALL, TEXT }

const val DEFAULT_BANNER =
    "SYSREADOUT INDUSTRIES OPERATING SYSTEM\nCOPYRIGHT 2026-{year} SYSREADOUT INC.\n- {device} -"

val LOG_INTERVALS = listOf(1, 2, 5, 10)

data class LauncherPrefs(
    val pinned: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val renames: Map<String, String> = emptyMap(),
    val showClock: Boolean = true,
    val showDate: Boolean = true,
    val showLog: Boolean = true,
    val entryStyle: EntryStyle = EntryStyle.FROSTED,
    val hAlign: HAlign = HAlign.START,
    val vAlign: VAlign = VAlign.CENTER,
    val swipeLeft: Gesture = Gesture.Action(GestureAction.CAMERA),
    val swipeRight: Gesture = Gesture.Action(GestureAction.DIALER),
    val doubleTapLock: Boolean = true,
    val autoKeyboard: Boolean = true,
    val autoLaunch: Boolean = true,
    val searchContacts: Boolean = false,
    val contactAction: ContactAction = ContactAction.OPEN,
    val hiddenContacts: Set<String> = emptySet(),
    val webSearch: Boolean = false,
    val appShortcuts: Boolean = false,
    val sortByHistory: Boolean = true,
    val logRows: List<String> = ProbeCatalog.DEFAULT_IDS,
    val logIntervalSec: Int = 2,
    val showStream: Boolean = true,
    val streamTimestamps: Boolean = false,
    val showBanner: Boolean = true,
    val banner: String = DEFAULT_BANNER,
    val bannerAlign: HAlign = HAlign.CENTER,
    val lockMode: LockMode = LockMode.SNAPSHOT,
    val snapshotPrivate: Boolean = true,
    val oled: Boolean = false,
    val logLayout: LogLayout = LogLayout.CLASSIC,
    val feedNewestAtTop: Boolean = true,
)

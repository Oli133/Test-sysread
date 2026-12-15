package com.asnidev.sysreadout

import android.os.Bundle
import android.view.Choreographer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.asnidev.sysreadout.data.Gesture
import com.asnidev.sysreadout.data.GestureAction
import com.asnidev.sysreadout.system.LockScreenOverlay
import com.asnidev.sysreadout.ui.CrtLayer
import com.asnidev.sysreadout.ui.Drawer
import com.asnidev.sysreadout.ui.HomeScreen
import com.asnidev.sysreadout.ui.LogBackdrop
import com.asnidev.sysreadout.ui.settings.SettingsColors
import com.asnidev.sysreadout.ui.settings.SettingsScreen

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val palette = darkColorScheme(
                primary = SettingsColors.Accent,
                background = SettingsColors.Bg,
                surface = SettingsColors.Card,
                onPrimary = Color.Black,
                onBackground = SettingsColors.Text,
                onSurface = SettingsColors.Text,
            )
            MaterialTheme(colorScheme = palette) {
                FpsTracker { fps -> vm.updateFps(fps) }
                LauncherRoot(vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.setVisible(true)
    }

    override fun onPause() {
        vm.setVisible(false)
        super.onPause()
    }
}

@Composable
private fun FpsTracker(onFps: (Float) -> Unit) {
    DisposableEffect(Unit) {
        var frames = 0
        var lastNs = System.nanoTime()
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                frames++
                val dt = frameTimeNanos - lastNs
                if (dt >= 1_000_000_000L) {
                    onFps((frames * 1_000_000_000f) / dt.toFloat())
                    frames = 0
                    lastNs = frameTimeNanos
                }
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        Choreographer.getInstance().postFrameCallback(cb)
        onDispose { Choreographer.getInstance().removeFrameCallback(cb) }
    }
}

@Composable
private fun LauncherRoot(vm: LauncherViewModel) {
    val prefs by vm.prefs.collectAsState()
    val monitor by vm.monitor.collectAsState()
    val theme by vm.effectiveTheme.collectAsState()
    val savedTheme by vm.savedTheme.collectAsState()
    val userPresets by vm.userPresets.collectAsState()
    val customFonts by vm.customFonts.collectAsState()
    val apps by vm.apps.collectAsState()
    val shortcuts by vm.shortcuts.collectAsState()
    val contacts by vm.contacts.collectAsState()
    val history by vm.history.collectAsState()
    val safeMode by vm.safeMode.collectAsState()
    val lockImagePath by vm.lockImagePath.collectAsState()
    val screen by vm.screen.collectAsState()
    val settingsStack by vm.settingsStack.collectAsState()
    val locked by vm.locked.collectAsState()
    val frame by vm.frame.collectAsState()
    val menuCapacity by vm.menuCapacity.collectAsState()

    val bg = Color(theme.background)
    val app = SysReadoutApp.instance

    Box(modifier = Modifier.fillMaxSize().background(bg)) {
        if (theme.crt.menuToo) {
            CrtLayer(crt = theme.crt) {
                if (prefs.showLog) {
                    LogBackdrop(prefs, theme, customFonts, frame, safeMode, onFeedCapacity = vm::setFeedCapacity)
                }
                HomeScreen(
                    prefs = prefs,
                    theme = theme,
                    customFonts = customFonts,
                    apps = apps,
                    safeMode = safeMode,
                    menuCapacity = menuCapacity,
                    appLabel = vm::appLabel,
                    onMenuCapacity = vm::setMenuCapacity,
                    onLaunchApp = vm::launchApp,
                    onMovePinned = vm::movePinnedApp,
                    onUnpin = vm::unpinApp,
                    onRename = vm::renameApp,
                    onAppInfo = { app.appRepo.openAppInfo(it) },
                    onSwipeUp = { vm.setScreen(Screen.DRAWER) },
                    onSwipeDown = { vm.performGesture(Gesture.Action(GestureAction.NOTIFICATIONS)) },
                    onSwipeLeft = { vm.performGesture(prefs.swipeLeft) },
                    onSwipeRight = { vm.performGesture(prefs.swipeRight) },
                    onDoubleTap = vm::triggerLock,
                    onLongPressEmpty = {
                        vm.resetSettings()
                        vm.setScreen(Screen.SETTINGS)
                    },
                    onLeaveSafeMode = vm::leaveSafeMode,
                )
            }
        } else {
            if (prefs.showLog) {
                CrtLayer(crt = theme.crt) {
                    LogBackdrop(prefs, theme, customFonts, frame, safeMode, onFeedCapacity = vm::setFeedCapacity)
                }
            }
            HomeScreen(
                prefs = prefs,
                theme = theme,
                customFonts = customFonts,
                apps = apps,
                safeMode = safeMode,
                menuCapacity = menuCapacity,
                appLabel = vm::appLabel,
                onMenuCapacity = vm::setMenuCapacity,
                onLaunchApp = vm::launchApp,
                onMovePinned = vm::movePinnedApp,
                onUnpin = vm::unpinApp,
                onRename = vm::renameApp,
                onAppInfo = { app.appRepo.openAppInfo(it) },
                onSwipeUp = { vm.setScreen(Screen.DRAWER) },
                onSwipeDown = { vm.performGesture(Gesture.Action(GestureAction.NOTIFICATIONS)) },
                onSwipeLeft = { vm.performGesture(prefs.swipeLeft) },
                onSwipeRight = { vm.performGesture(prefs.swipeRight) },
                onDoubleTap = vm::triggerLock,
                onLongPressEmpty = {
                    vm.resetSettings()
                    vm.setScreen(Screen.SETTINGS)
                },
                onLeaveSafeMode = vm::leaveSafeMode,
            )
        }

        if (screen == Screen.DRAWER) {
            Drawer(
                prefs = prefs,
                theme = theme,
                customFonts = customFonts,
                apps = apps,
                shortcuts = if (prefs.appShortcuts) shortcuts else shortcuts.filter { it.pinned },
                contacts = contacts,
                history = history,
                appLabel = vm::appLabel,
                onLaunchApp = vm::launchApp,
                onLaunchShortcut = vm::launchShortcut,
                onOpenContact = vm::openContact,
                onPinApp = vm::pinApp,
                onUnpinApp = vm::unpinApp,
                onRenameApp = vm::renameApp,
                onHideApp = vm::hideApp,
                onUninstallApp = vm::uninstallApp,
                onAppInfo = { app.appRepo.openAppInfo(it) },
                onRemoveShortcut = vm::removeShortcut,
                onHideContact = vm::hideContact,
                onToast = vm::toast,
                onClose = { vm.setScreen(Screen.HOME) },
            )
        }

        if (screen == Screen.SETTINGS) {
            SettingsScreen(
                vm = vm,
                stack = settingsStack,
                prefs = prefs,
                monitor = monitor,
                theme = savedTheme,
                userPresets = userPresets,
                customFonts = customFonts,
                apps = apps,
                contacts = contacts,
                safeMode = safeMode,
                lockImagePath = lockImagePath,
                menuCapacity = menuCapacity,
                onClose = { vm.setScreen(Screen.HOME) },
            )
        }

        if (locked) {
            LockScreenOverlay(
                prefs = prefs,
                theme = theme,
                customFonts = customFonts,
                frame = frame,
                bannerCtx = vm.bannerContext(),
                lockImagePath = lockImagePath,
                onUnlock = vm::unlock,
            )
        }
    }
}

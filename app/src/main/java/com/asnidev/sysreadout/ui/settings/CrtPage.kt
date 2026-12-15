package com.asnidev.sysreadout.ui.settings

import androidx.compose.runtime.Composable
import com.asnidev.sysreadout.LauncherViewModel
import com.asnidev.sysreadout.data.CrtConfig
import com.asnidev.sysreadout.data.Theme

@Composable
fun CrtPage(vm: LauncherViewModel, theme: Theme) {
    val crt = theme.crt
    fun updateCrt(fn: (CrtConfig) -> CrtConfig) {
        vm.updateTheme { it.copy(crt = fn(it.crt).clamped()) }
    }

    Section("scope")
    Toggle("apply to clock & menu too", crt.menuToo) { v -> updateCrt { it.copy(menuToo = v) } }

    Section("effects")
    SliderRow("phosphor glow", crt.glow) { v -> updateCrt { it.copy(glow = v) } }
    SliderRow("scanlines", crt.scanlines) { v -> updateCrt { it.copy(scanlines = v) } }
    SliderRow("vignette", crt.vignette) { v -> updateCrt { it.copy(vignette = v) } }
    SliderRow("curvature", crt.curvature) { v -> updateCrt { it.copy(curvature = v) } }
    SliderRow("chromatic fringe", crt.fringe) { v -> updateCrt { it.copy(fringe = v) } }
    SliderRow("flicker", crt.flicker) { v -> updateCrt { it.copy(flicker = v) } }
    SliderRow("phosphor grain", crt.grain) { v -> updateCrt { it.copy(grain = v) } }

    if (!crt.isOff) {
        Section("reset")
        SettingRow("turn all crt effects off", "reset", onClick = {
            vm.updateTheme { it.copy(crt = CrtConfig.OFF) }
        })
    }
}

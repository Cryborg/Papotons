package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

private val SIMULATED_STATUS_BAR_HEIGHT = 24.dp

/**
 * A device whose window is [size], with an ordinary status bar. To fit a window larger than the emulator's
 * screen, [DeviceConfigurationOverride.WindowSize] lowers the density, but the emulator's insets keep their
 * pixels: its status bar grew threefold and flattened the cells (a 1280 × 800 tablet got wide cells). It is
 * replaced by the simulated device's own. Not `DeviceConfigurationOverride.WindowInsets`: it hosts the
 * content in a new view, which loses the simulated window size.
 */
@Composable
internal fun SimulatedWindow(size: DpSize, content: @Composable () -> Unit) {
    DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(size)) {
        Box(modifier = Modifier.consumeWindowInsets(WindowInsets.safeDrawing).padding(top = SIMULATED_STATUS_BAR_HEIGHT)) {
            content()
        }
    }
}

package com.wobblebot.papotons.ui

import android.os.Build
import android.util.Log
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.wobblebot.papotons.ui.theme.LocalIsDarkTheme

private const val TAG = "SystemBars"

/**
 * Hides a window's navigation bar: a swipe from the edge brings it back over the app for a moment.
 * The status bar is decided apart ([setStatusBarHidden]).
 */
fun hideNavigationBar(controller: WindowInsetsControllerCompat) {
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.navigationBars())
}

/**
 * In a low window (phone in landscape), the status bar's height goes to the cells: it swipes back over the
 * app like the navigation bar. The board does not reserve its room there.
 */
fun setStatusBarHidden(controller: WindowInsetsControllerCompat, isHidden: Boolean) {
    val statusBars = WindowInsetsCompat.Type.statusBars()
    if (isHidden) controller.hide(statusBars) else controller.show(statusBars)
}

/** System bar icons follow the app's theme, not Android's: dark on light, light on dark. */
fun applySystemBarAppearance(window: Window, view: View, isDark: Boolean): WindowInsetsControllerCompat =
    WindowCompat.getInsetsController(window, view).apply {
        isAppearanceLightStatusBars = !isDark
        isAppearanceLightNavigationBars = !isDark
    }

/**
 * In an edge-to-edge Dialog: its window is separate, its bars do not follow the activity's. They are
 * first made transparent where the platform could still paint them: never icons on a background that
 * is not the app's. Replayed when the theme changes with the Dialog open. [hidesNavigationBar]: the
 * activity's hiding does not apply to this window.
 */
@Composable
fun DialogSystemBars(hidesNavigationBar: Boolean = false) {
    val view = LocalView.current
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    val isDark = LocalIsDarkTheme.current
    SideEffect {
        if (dialogWindow == null) {
            Log.w(TAG, "Dialog window not found, system bar icons left as they are")
        } else {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) makeSystemBarsTransparent(dialogWindow)
            val controller = applySystemBarAppearance(dialogWindow, view, isDark)
            if (hidesNavigationBar) hideNavigationBar(controller)
        }
    }
}

/** Before Android 15 only: afterwards the platform ignores these colours (edge to edge enforced). */
@Suppress("DEPRECATION")
private fun makeSystemBarsTransparent(window: Window) {
    window.statusBarColor = android.graphics.Color.TRANSPARENT
    window.navigationBarColor = android.graphics.Color.TRANSPARENT
}

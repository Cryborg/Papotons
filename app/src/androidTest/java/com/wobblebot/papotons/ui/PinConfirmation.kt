package com.wobblebot.papotons.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry

private const val PIN_CANCEL_BUTTON_ID = "com.android.systemui:id/screen_pinning_cancel_button"

/**
 * The app asks to be pinned at launch (exit lock, on by default) and Android's confirmation covers the
 * adults' bar: touches aimed there fail with "Failed to inject touch input". Refusing it keeps the app
 * unpinned for the rest of the test, since the request is not repeated before the next return to the
 * foreground. Returns whether a confirmation was refused.
 */
fun refusePinConfirmation(): Boolean {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    // System windows are only listed to an automation that asks for them.
    automation.serviceInfo = automation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
    val cancelButton = automation.windows.asSequence()
        .mapNotNull { it.root }
        .flatMap { it.findAccessibilityNodeInfosByViewId(PIN_CANCEL_BUTTON_ID) }
        .firstOrNull() ?: return false
    return cancelButton.performAction(AccessibilityNodeInfo.ACTION_CLICK)
}

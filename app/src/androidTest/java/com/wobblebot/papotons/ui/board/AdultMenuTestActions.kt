package com.wobblebot.papotons.ui.board

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R

/**
 * Opens the adults' menu unless a retry left it open (a second touch on More would close it), then touches
 * the entry. Open is told by the Bureau entry: « Réglages » is also the title of the settings screen.
 */
fun SemanticsNodeInteractionsProvider.clickAdultMenuEntry(@StringRes entry: Int) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    if (onAllNodesWithText(context.getString(R.string.adult_bar_leave)).fetchSemanticsNodes().isEmpty()) {
        onNodeWithContentDescription(context.getString(R.string.adult_bar_more)).performClick()
    }
    onNodeWithText(context.getString(entry)).performClick()
}

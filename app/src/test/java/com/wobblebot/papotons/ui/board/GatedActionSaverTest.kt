package com.wobblebot.papotons.ui.board

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Le contrôle en cours survit à la rotation et à la mort du processus, avec l'accompagnant ou l'enfant visé. */
class GatedActionSaverTest {
    private val scope = SaverScope { true }

    private fun roundTrip(action: GatedAction?): GatedAction? =
        with(GatedActionSaver) { scope.save(action) }?.let(GatedActionSaver::restore)

    @Test
    fun `every gated action comes back as it was`() {
        val actions = listOf(
            GatedAction.OpenSettings,
            GatedAction.AcknowledgeLostBoards,
            GatedAction.RestoreBackup,
            GatedAction.LeaveApp,
            GatedAction.SignIn(caregiverId = 2),
            GatedAction.SignIn(caregiverId = null),
            GatedAction.SwitchProfile(profileId = 3),
        )
        for (action in actions) assertEquals(action, roundTrip(action))
    }

    /** A value from another version: no gate rather than a wrong one. */
    @Test
    fun `an unreadable value opens no gate`() {
        for (saved in listOf("SwitchProfile:abc", "Unknown")) assertNull(GatedActionSaver.restore(saved))
    }

    @Test
    fun `no gate open, nothing comes back`() {
        assertNull(roundTrip(null))
    }
}

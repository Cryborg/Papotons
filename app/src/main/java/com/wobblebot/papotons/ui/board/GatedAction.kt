package com.wobblebot.papotons.ui.board

import androidx.compose.runtime.saveable.Saver

private const val SIGN_IN_PREFIX = "SignIn:"
private const val SWITCH_PROFILE_PREFIX = "SwitchProfile:"

/** What the adults' gate (a caregiver's code, or the calculation) opens once passed. */
internal sealed interface GatedAction {
    data object OpenSettings : GatedAction
    data object AcknowledgeLostBoards : GatedAction
    data object RestoreBackup : GatedAction

    /** Protected Home button: leaves Papotons without opening the caregiver mode. */
    data object LeaveApp : GatedAction

    /** A caregiver touched in the people list; `null`: the calculation, with no caregiver. */
    data class SignIn(val caregiverId: Long?) : GatedAction

    /** Another child touched in user mode: the mode opens, then their boards. */
    data class SwitchProfile(val profileId: Long) : GatedAction
}

private val SIMPLE_GATED_ACTIONS = listOf(GatedAction.OpenSettings, GatedAction.AcknowledgeLostBoards, GatedAction.RestoreBackup, GatedAction.LeaveApp)

/** Saved (rotation, process death): restoring it only asks for the code or the answer again. */
internal val GatedActionSaver = Saver<GatedAction?, String>(
    save = { action ->
        when (action) {
            null -> null
            is GatedAction.SignIn -> SIGN_IN_PREFIX + action.caregiverId?.toString().orEmpty()
            is GatedAction.SwitchProfile -> SWITCH_PROFILE_PREFIX + action.profileId
            GatedAction.OpenSettings, GatedAction.AcknowledgeLostBoards, GatedAction.RestoreBackup, GatedAction.LeaveApp -> action.toString()
        }
    },
    restore = { saved ->
        when {
            saved.startsWith(SIGN_IN_PREFIX) -> GatedAction.SignIn(saved.removePrefix(SIGN_IN_PREFIX).toLongOrNull())
            saved.startsWith(SWITCH_PROFILE_PREFIX) -> saved.removePrefix(SWITCH_PROFILE_PREFIX).toLongOrNull()?.let(GatedAction::SwitchProfile)
            else -> SIMPLE_GATED_ACTIONS.firstOrNull { it.toString() == saved }
        }
    },
)

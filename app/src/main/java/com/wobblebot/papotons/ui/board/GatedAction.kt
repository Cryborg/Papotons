package com.wobblebot.papotons.ui.board

import androidx.compose.runtime.saveable.Saver

private const val SIGN_IN_PREFIX = "SignIn:"
private const val SWITCH_PROFILE_PREFIX = "SwitchProfile:"

/** Ce qu'ouvre le contrôle des adultes (code d'un accompagnant, ou calcul) quand il est passé. */
internal sealed interface GatedAction {
    data object OpenSettings : GatedAction
    data object AcknowledgeLostBoards : GatedAction
    data object RestoreBackup : GatedAction

    /** Bureau protégé : quitte Papotons sans ouvrir le mode accompagnant. */
    data object LeaveApp : GatedAction

    /** Un accompagnant touché dans la liste des personnes ; `null` : le calcul, sans accompagnant. */
    data class SignIn(val caregiverId: Long?) : GatedAction

    /** Un autre enfant touché en mode utilisateur : le mode s'ouvre, puis ses grilles. */
    data class SwitchProfile(val profileId: Long) : GatedAction
}

private val SIMPLE_GATED_ACTIONS = listOf(GatedAction.OpenSettings, GatedAction.AcknowledgeLostBoards, GatedAction.RestoreBackup, GatedAction.LeaveApp)

/** Sauvé (rotation, mort du processus) : le restaurer ne fait que redemander le code ou la réponse. */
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

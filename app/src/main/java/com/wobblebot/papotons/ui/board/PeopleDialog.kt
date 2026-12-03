package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.wobblebot.papotons.caregiver.Caregiver
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.Profile
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import com.wobblebot.papotons.ui.settings.BadgeColors
import com.wobblebot.papotons.ui.settings.NAME_MAX_LINES
import com.wobblebot.papotons.ui.settings.NameBadge
import com.wobblebot.papotons.ui.settings.ROW_ICON_SPACING
import com.wobblebot.papotons.ui.settings.gridBadgeColors
import com.wobblebot.papotons.ui.settings.peopleBadgeColors
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private val PEOPLE_SECTION_SPACING = 16.dp
private val PERSON_ROW_MIN_HEIGHT = 56.dp
private val PERSON_ROW_VERTICAL_PADDING = 8.dp

/**
 * "Who uses Papotons?", opened by the name in the bottom bar: the children and the caregivers. Touching
 * a caregiver opens THEIR gate; touching another child goes through the gate in user mode. The caller
 * decides (from the current mode, read at the tap); the dialog only reports who was touched. With no
 * caregiver, the calculation stays the door to the caregiver mode.
 */
@Composable
fun PeopleDialog(
    profiles: ImmutableList<Profile>,
    openProfileId: Long?,
    /** `null` until the list is read: the section hides rather than wrongly say "none". */
    caregivers: ImmutableList<Caregiver>?,
    session: CaregiverSession?,
    onProfileChosen: (Long) -> Unit,
    onCaregiverChosen: (Long) -> Unit,
    onSignInByCalculation: () -> Unit,
    onSignOut: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        // A tap outside never closes a dialog: only its buttons and back do.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.people_title)) },
        // Scrollable: with a large font, a big family would push "Close" out of the window.
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PEOPLE_SECTION_SPACING),
            ) {
                Text(stringResource(if (session != null) R.string.people_caregiver_mode_explanation else R.string.people_user_mode_explanation))
                if (session != null) {
                    // In the text, not among the buttons: with a large font, two long buttons on one line get cut.
                    OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.caregiver_mode_sign_out))
                    }
                }
                PeopleSection(stringResource(R.string.people_users)) {
                    for (profile in profiles) {
                        val isOpen = profile.id == openProfileId
                        PersonRow(
                            name = profile.name,
                            badgeColors = if (isOpen) gridBadgeColors() else peopleBadgeColors(),
                            mark = if (isOpen) stringResource(R.string.profile_open) else null,
                            actionLabel = stringResource(R.string.people_user_action),
                            onClick = if (isOpen) null else { { onProfileChosen(profile.id) } },
                        )
                    }
                }
                if (caregivers != null) {
                    PeopleSection(stringResource(R.string.people_caregivers)) {
                        if (caregivers.isEmpty()) {
                            Text(stringResource(R.string.people_no_caregiver))
                            if (session == null) {
                                OutlinedButton(onClick = onSignInByCalculation, modifier = Modifier.fillMaxWidth().padding(top = PERSON_ROW_VERTICAL_PADDING)) {
                                    Text(stringResource(R.string.people_sign_in_by_calculation))
                                }
                            }
                        }
                        for (caregiver in caregivers) {
                            val isSignedIn = session?.caregiverId == caregiver.id
                            PersonRow(
                                name = caregiver.name,
                                badgeColors = if (isSignedIn) gridBadgeColors() else peopleBadgeColors(),
                                mark = if (isSignedIn) stringResource(R.string.people_signed_in) else null,
                                actionLabel = stringResource(R.string.people_caregiver_action),
                                onClick = if (isSignedIn) null else { { onCaregiverChosen(caregiver.id) } },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onClose) {
                Text(stringResource(R.string.people_close))
            }
        },
    )
}

@Composable
private fun PeopleSection(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

/**
 * One person, read as one block (name, then mark). Without [onClick] (the open child, the signed-in
 * caregiver), the row is no target: touching it would do nothing.
 */
@Composable
private fun PersonRow(name: String, badgeColors: BadgeColors, mark: String?, actionLabel: String, onClick: (() -> Unit)?) {
    val target = if (onClick != null) Modifier.clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {}
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PERSON_ROW_MIN_HEIGHT)
            .then(target)
            .padding(vertical = PERSON_ROW_VERTICAL_PADDING),
    ) {
        NameBadge(name, badgeColors)
        Spacer(modifier = Modifier.width(ROW_ICON_SPACING))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = MaterialTheme.typography.bodyLarge, maxLines = NAME_MAX_LINES, overflow = TextOverflow.Ellipsis)
            if (mark != null) Text(text = mark, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (mark != null) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Preview
@Composable
private fun PeopleDialogPreview() {
    PeopleDialog(
        profiles = persistentListOf(
            Profile(id = 1, name = "Léo", isExitLocked = true, voiceName = null, speechRate = SpeechRate.NORMAL, theme = ThemeChoice.LIGHT, clearsSentenceAfterSpeaking = false, returnsHomeAfterFolderWord = false, agreesVerbsWithSubject = false),
            Profile(id = 2, name = "Emma", isExitLocked = false, voiceName = null, speechRate = SpeechRate.NORMAL, theme = ThemeChoice.LIGHT, clearsSentenceAfterSpeaking = false, returnsHomeAfterFolderWord = false, agreesVerbsWithSubject = false),
        ),
        openProfileId = 1,
        caregivers = persistentListOf(Caregiver(id = 1, name = "Marie", codeResetAtMs = null)),
        session = CaregiverSession(caregiverId = 1),
        onProfileChosen = {},
        onCaregiverChosen = {},
        onSignInByCalculation = {},
        onSignOut = {},
        onClose = {},
    )
}

package com.wobblebot.papotons.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wobblebot.papotons.apps.appName
import com.wobblebot.papotons.apps.AppsSettingsActions
import com.wobblebot.papotons.apps.AppsSettingsPage
import com.wobblebot.papotons.apps.AppsUiState
import com.wobblebot.papotons.caregiver.Caregiver
import com.wobblebot.papotons.caregiver.CaregiverActions
import com.wobblebot.papotons.caregiver.CaregiversPage
import com.wobblebot.papotons.caregiver.CaregiversUiState
import com.wobblebot.papotons.R
import com.wobblebot.papotons.backup.BackupActions
import com.wobblebot.papotons.backup.BackupSection
import com.wobblebot.papotons.backup.BackupUiState
import com.wobblebot.papotons.data.PreferencesReset
import com.wobblebot.papotons.ui.board.CaregiverSession
import com.wobblebot.papotons.ui.board.singleLine
import com.wobblebot.papotons.ui.theme.CaregiverModeBackground
import com.wobblebot.papotons.ui.theme.CaregiverModeContent
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Profile
import com.wobblebot.papotons.domain.Screen
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import com.wobblebot.papotons.speech.VoiceOption
import com.wobblebot.papotons.ui.about.AboutDialog
import com.wobblebot.papotons.ui.DialogSystemBars
import com.wobblebot.papotons.update.UpdateReadyDialog
import com.wobblebot.papotons.update.UpdateStatus
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private val HEADER_MIN_HEIGHT = 64.dp
private val HEADER_PADDING = 4.dp
private val HEADER_TITLE_SPACING = 8.dp
private val PROFILE_CARD_PADDING = 16.dp
private val PROFILE_CARD_SPACING = 16.dp

/** Un titre de page tient sur deux lignes à police agrandie ; TalkBack lit le titre entier (`paneTitle`). */
private const val TITLE_MAX_LINES = 2

/** Largeur de carte, à police normale, sous laquelle « Changer » passe sous le prénom ; grandit avec la police. */
private val PROFILE_CARD_BUTTON_BESIDE_MIN_WIDTH = 300.dp

/** Ce qu'il faut aux Réglages en plus de la page ouverte. */
@Immutable
data class SettingsContent(
    /** Le nom de la grille affichée derrière les Réglages, `null` tant qu'elle n'est pas chargée. */
    val boardName: String? = null,
    val caregiverSession: CaregiverSession? = null,
    /** Les écrans de l'utilisateur ouvert, dans l'ordre des onglets ; vide tant qu'aucune grille n'est affichée. */
    val screens: ImmutableList<Screen>,
    val screensState: ScreensUiState,
    /** La taille présélectionnée d'un nouvel écran : celle de l'écran affiché. */
    val newScreenSize: BoardSize,
    val profiles: ProfilesUiState,
    /** Les voix au choix, dans l'ordre de leur numéro ; vide tant que la voix n'est pas prête. */
    val voices: ImmutableList<VoiceOption>,
    val onlineQuestions: OnlineQuestionsSetting,
    val caregivers: CaregiversUiState,
    val backup: BackupUiState,
    /** L'appli est épinglée en ce moment (l'option cochée ne fait que le demander). */
    val isAppPinned: Boolean,
    val updateStatus: UpdateStatus,
    val preferencesReset: PreferencesReset,
    /** Les applis de l'utilisateur ouvert. */
    val apps: AppsUiState = AppsUiState(),
    /** Papotons peut s'afficher par-dessus les autres applis (sinon, aucune appli ne s'ouvre). */
    val canDrawOverlays: Boolean = true,
)

/**
 * L'écran des adultes, en plein écran, ouvert derrière le contrôle : un accueil en sections, et une
 * sous-page par sujet. La page vit dans le ViewModel (jamais restaurée après la mort du processus). Le
 * retour arrière passe par `onDismissRequest`, seul chemin que prend aussi Échap : d'une sous-page à
 * l'accueil, de l'accueil à la fermeture. « À propos » et les modales ne sont jamais sauvés (une
 * rotation les ferme) : sauvés, ils se rouvriraient seuls après la mort du processus.
 */
@Composable
fun SettingsDialog(
    page: SettingsPage,
    content: SettingsContent,
    profileActions: ProfileActions,
    caregiverActions: CaregiverActions,
    screenActions: ScreenActions,
    voiceActions: VoiceActions,
    appsActions: AppsSettingsActions,
    onPageChosen: (SettingsPage) -> Unit,
    onEditBoards: () -> Unit,
    backupActions: BackupActions,
    onStartUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onAcknowledgePreferencesReset: (PreferencesReset) -> Unit,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onSignOut: () -> Unit,
) {
    var isAboutOpen by remember { mutableStateOf(false) }
    var isUpdateConfirmOpen by remember { mutableStateOf(false) }
    // Une mise à jour qui n'est plus prête referme la demande : sans ça, elle se rouvrirait seule au prochain téléchargement.
    LaunchedEffect(content.updateStatus) {
        if (content.updateStatus != UpdateStatus.ReadyToInstall) isUpdateConfirmOpen = false
    }
    val title = stringResource(R.string.settings_title)
    val back = { if (page == SettingsPage.Home) onClose() else onPageChosen(SettingsPage.Home) }
    Dialog(
        onDismissRequest = back,
        // Bord à bord : safeDrawingPadding tient lui-même compte des barres système. Le titre de
        // fenêtre est ce que TalkBack annonce à l'ouverture ; chaque page porte ensuite le sien.
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false,
            windowTitle = title,
        ),
    ) {
        DialogSystemBars(hidesNavigationBar = true)
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(modifier = Modifier.safeDrawingPadding()) {
                val pageTitle = pageTitle(page, content)
                SettingsHeader(page, pageTitle, onBack = back)
                // L'accueil garde sa position au retour d'une sous-page ; une sous-page s'ouvre en haut.
                val homeScroll = rememberScrollState()
                key(page) {
                    val pageScroll = if (page == SettingsPage.Home) homeScroll else rememberScrollState()
                    Column(
                        modifier = Modifier
                            .verticalScroll(pageScroll)
                            .padding(PAGE_PADDING)
                            .semantics { paneTitle = pageTitle },
                        verticalArrangement = pageArrangement,
                    ) {
                        when (page) {
                            SettingsPage.Home -> SettingsHome(
                                content = content,
                                onPageChosen = onPageChosen,
                                onEditBoards = onEditBoards,
                                onShare = onShare,
                                onPrint = onPrint,
                                onSignOut = onSignOut,
                                profileActions = profileActions,
                                backupActions = backupActions,
                                onStartUpdate = onStartUpdate,
                                onInstallUpdate = { isUpdateConfirmOpen = true },
                                onAbout = { isAboutOpen = true },
                                onAcknowledgePreferencesReset = onAcknowledgePreferencesReset,
                            )
                            SettingsPage.Profiles -> ProfilesPage(content.profiles, profileActions)
                            SettingsPage.Caregivers -> CaregiversPage(content.caregivers, caregiverActions)
                            SettingsPage.Screens -> ScreensPage(content.screens, content.screensState, content.newScreenSize, screenActions)
                            SettingsPage.Voice -> VoicePage(content.profiles, content.voices, content.onlineQuestions, voiceActions)
                            SettingsPage.Theme -> ThemePage(content.profiles, profileActions.onThemeChosen)
                            SettingsPage.Apps -> content.profiles.openProfileName()?.let { name ->
                                AppsSettingsPage(name, content.apps, content.canDrawOverlays, appsActions)
                            }
                        }
                    }
                }
            }
        }
    }
    if (isAboutOpen) {
        AboutDialog(onClose = { isAboutOpen = false })
    }
    // Un « Installer » raté relit l'état : la modale tombe dès que la mise à jour n'est plus prête.
    if (isUpdateConfirmOpen && content.updateStatus == UpdateStatus.ReadyToInstall) {
        UpdateReadyDialog(onInstall = onInstallUpdate, onLater = { isUpdateConfirmOpen = false })
    }
}

@Composable
private fun pageTitle(page: SettingsPage, content: SettingsContent): String = when (page) {
    SettingsPage.Home -> stringResource(R.string.settings_title)
    SettingsPage.Profiles -> stringResource(R.string.settings_profiles)
    SettingsPage.Caregivers -> stringResource(R.string.settings_caregivers)
    SettingsPage.Screens -> content.profiles.openProfileName()
        ?.let { stringResource(R.string.settings_screens_of, it) }
        ?: stringResource(R.string.settings_screens)
    SettingsPage.Voice -> content.profiles.openProfileName()
        ?.let { stringResource(R.string.settings_voice_of, it) }
        ?: stringResource(R.string.settings_voice)
    SettingsPage.Theme -> content.profiles.openProfileName()
        ?.let { stringResource(R.string.settings_theme_of, it) }
        ?: stringResource(R.string.settings_theme)
    SettingsPage.Apps -> content.profiles.openProfileName()
        ?.let { stringResource(R.string.settings_apps_of, it) }
        ?: stringResource(R.string.settings_apps)
}

/** Fermer à l'accueil, revenir en sous-page ; le titre est le titre de la page. */
@Composable
private fun SettingsHeader(page: SettingsPage, title: String, onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HEADER_MIN_HEIGHT)
            .padding(horizontal = HEADER_PADDING),
    ) {
        IconButton(onClick = onBack) {
            if (page == SettingsPage.Home) {
                Icon(painterResource(R.drawable.ic_clear), stringResource(R.string.settings_close))
            } else {
                Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.settings_back))
            }
        }
        Spacer(modifier = Modifier.width(HEADER_TITLE_SPACING))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = TITLE_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
    }
}

@Composable
private fun ColumnScope.SettingsHome(
    content: SettingsContent,
    onPageChosen: (SettingsPage) -> Unit,
    onEditBoards: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onSignOut: () -> Unit,
    profileActions: ProfileActions,
    backupActions: BackupActions,
    onStartUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onAbout: () -> Unit,
    onAcknowledgePreferencesReset: (PreferencesReset) -> Unit,
) {
    PreferencesResetCard(content.preferencesReset, onAcknowledgePreferencesReset)
    content.caregiverSession?.let { session -> CaregiverModeCard(caregiverModeOpener(session, content.caregivers.caregivers), onSignOut) }
    val openProfile = content.profiles.openProfile()
    val openName = openProfile?.name
    if (openName != null) OpenProfileCard(openName, onChange = { onPageChosen(SettingsPage.Profiles) })
    if (content.boardName != null) {
        SettingsSection(stringResource(R.string.settings_section_this_board, singleLine(content.boardName))) {
            SettingsRow(R.drawable.ic_share, gridBadgeColors(), stringResource(R.string.share_open), stringResource(R.string.share_description), onShare)
            SettingsDivider()
            SettingsRow(R.drawable.ic_print, gridBadgeColors(), stringResource(R.string.print_open), stringResource(R.string.print_description), onPrint)
        }
    }
    SettingsSection(if (openName != null) stringResource(R.string.settings_section_grids_of, openName) else stringResource(R.string.settings_section_grids)) {
        SettingsRow(R.drawable.ic_edit, gridBadgeColors(), stringResource(R.string.edit_open), stringResource(R.string.settings_edit_description), onEditBoards)
        SettingsDivider()
        SettingsRow(
            icon = R.drawable.ic_grid_view,
            badgeColors = gridBadgeColors(),
            title = stringResource(R.string.settings_screens),
            // Grille pas encore lue : rien, plutôt qu'une liste vide à tort.
            summary = content.screens.takeIf { it.isNotEmpty() }?.joinToString(separator = stringResource(R.string.names_separator)) { it.name },
            summaryMaxLines = NAMES_SUMMARY_MAX_LINES,
            onClick = { onPageChosen(SettingsPage.Screens) },
        )
        if (openProfile != null) {
            SettingsDivider()
            SettingsRow(
                icon = R.drawable.ic_record_voice_over,
                badgeColors = gridBadgeColors(),
                title = stringResource(R.string.settings_voice),
                summary = voiceSummary(openProfile.voiceName, openProfile.speechRate, content.voices),
                onClick = { onPageChosen(SettingsPage.Voice) },
            )
            SettingsDivider()
            SettingsRow(
                icon = R.drawable.ic_apps,
                badgeColors = gridBadgeColors(),
                title = stringResource(R.string.settings_apps),
                summary = content.apps.apps.takeIf { it.isNotEmpty() }
                    ?.map { appName(it.packageName) }
                    ?.joinToString(separator = stringResource(R.string.names_separator))
                    ?: stringResource(R.string.settings_apps_none),
                summaryMaxLines = NAMES_SUMMARY_MAX_LINES,
                onClick = { onPageChosen(SettingsPage.Apps) },
            )
            SettingsDivider()
            SettingsRow(
                icon = R.drawable.ic_contrast,
                badgeColors = gridBadgeColors(),
                title = stringResource(R.string.settings_theme),
                summary = stringResource(openProfile.theme.title),
                onClick = { onPageChosen(SettingsPage.Theme) },
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = R.drawable.ic_exit_to_app,
                badgeColors = gridBadgeColors(),
                title = stringResource(R.string.settings_exit_lock),
                summary = stringResource(R.string.settings_exit_lock_description),
                isChecked = openProfile.isExitLocked,
                enabled = !content.profiles.isWorking,
                onCheckedChange = { profileActions.onExitLockChanged(openProfile.id, it) },
            )
            // Coché ne veut pas dire épinglé : la confirmation d'Android a pu être refusée, souvent par l'enfant.
            if (openProfile.isExitLocked && !content.isAppPinned) {
                PageExplanation(stringResource(R.string.settings_exit_lock_not_pinned), Modifier.padding(bottom = ROW_VERTICAL_PADDING))
            }
            // The failures born on this page, each under its switch; the others stay on their own page.
            OptionFailure(content.profiles.failure, ProfileFailure.ExitLockNotSaved)
            SettingsDivider()
            SettingsSwitchRow(
                icon = R.drawable.ic_clear,
                badgeColors = gridBadgeColors(),
                title = stringResource(R.string.settings_clears_sentence),
                summary = stringResource(R.string.settings_clears_sentence_description),
                isChecked = openProfile.clearsSentenceAfterSpeaking,
                enabled = !content.profiles.isWorking,
                onCheckedChange = { profileActions.onClearsSentenceChanged(openProfile.id, it) },
            )
            OptionFailure(content.profiles.failure, ProfileFailure.SentenceClearingNotSaved)
            SettingsDivider()
            SettingsSwitchRow(
                icon = R.drawable.ic_home,
                badgeColors = gridBadgeColors(),
                title = stringResource(R.string.settings_returns_home),
                summary = stringResource(R.string.settings_returns_home_description),
                isChecked = openProfile.returnsHomeAfterFolderWord,
                enabled = !content.profiles.isWorking,
                onCheckedChange = { profileActions.onReturnsHomeChanged(openProfile.id, it) },
            )
            OptionFailure(content.profiles.failure, ProfileFailure.HomeReturnNotSaved)
            SettingsDivider()
            SettingsSwitchRow(
                icon = R.drawable.ic_spellcheck,
                badgeColors = gridBadgeColors(),
                title = stringResource(R.string.settings_agrees_verbs),
                summary = stringResource(R.string.settings_agrees_verbs_description),
                isChecked = openProfile.agreesVerbsWithSubject,
                enabled = !content.profiles.isWorking,
                onCheckedChange = { profileActions.onVerbAgreementChanged(openProfile.id, it) },
            )
            OptionFailure(content.profiles.failure, ProfileFailure.VerbAgreementNotSaved)
        }
    }
    SettingsSection(stringResource(R.string.settings_section_people)) {
        SettingsRow(
            icon = R.drawable.ic_group,
            badgeColors = peopleBadgeColors(),
            title = stringResource(R.string.settings_profiles),
            summary = content.profiles.profiles.joinToString(separator = stringResource(R.string.names_separator)) { it.name },
            summaryMaxLines = NAMES_SUMMARY_MAX_LINES,
            onClick = { onPageChosen(SettingsPage.Profiles) },
        )
        SettingsDivider()
        val caregivers = content.caregivers.caregivers
        SettingsRow(
            icon = R.drawable.ic_lock,
            badgeColors = peopleBadgeColors(),
            title = stringResource(R.string.settings_caregivers),
            // Inconnu tant que le fichier n'est pas lu : rien, plutôt que « Aucun » à tort.
            summary = when {
                caregivers == null -> null
                caregivers.isEmpty() -> stringResource(R.string.settings_caregivers_summary_none)
                else -> caregivers.joinToString(separator = stringResource(R.string.names_separator)) { it.name }
            },
            summaryMaxLines = if (caregivers.isNullOrEmpty()) Int.MAX_VALUE else NAMES_SUMMARY_MAX_LINES,
            onClick = { onPageChosen(SettingsPage.Caregivers) },
        )
    }
    BackupSection(content.backup, backupActions)
    SettingsSection(stringResource(R.string.settings_section_app)) {
        SettingsRow(
            icon = R.drawable.ic_info,
            badgeColors = appBadgeColors(),
            title = stringResource(R.string.about_open),
            summary = stringResource(R.string.settings_about_summary, AppVersion.current.versionName),
            onClick = onAbout,
        )
        // Starts with its own divider when it shows.
        UpdateRow(content.updateStatus, onStartUpdate, onInstallUpdate)
    }
}

/** [failure] under its switch, when it is [option]'s. */
@Composable
private fun OptionFailure(failure: ProfileFailure?, option: ProfileFailure) {
    if (failure == option) FailureText(stringResource(option.message), Modifier.padding(bottom = ROW_VERTICAL_PADDING))
}

/**
 * La mise à jour Play, seul endroit où elle se montre : derrière le contrôle, jamais devant la grille.
 * Absente quand il n'y a rien à proposer (ou hors du Play Store).
 */
@Composable
private fun UpdateRow(status: UpdateStatus, onStartUpdate: () -> Unit, onInstallUpdate: () -> Unit) {
    // Annoncée à chaque changement : la ligne touchée disparaît au retour de la fenêtre de Play, et le
    // téléchargement finit pendant que l'adulte est ailleurs. Le conteneur existe toujours, même vide :
    // TalkBack n'annonce que les changements d'un nœud déjà là.
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { UpdateRowContent(status, onStartUpdate, onInstallUpdate) }
}

@Composable
private fun UpdateRowContent(status: UpdateStatus, onStartUpdate: () -> Unit, onInstallUpdate: () -> Unit) {
    when (status) {
        UpdateStatus.None -> Unit
        UpdateStatus.Available -> {
            SettingsDivider()
            SettingsRow(R.drawable.ic_arrow_downward, appBadgeColors(), stringResource(R.string.update_available), stringResource(R.string.update_available_summary), onStartUpdate)
        }
        UpdateStatus.Downloading -> {
            SettingsDivider()
            PageExplanation(stringResource(R.string.update_downloading), Modifier.padding(vertical = ROW_VERTICAL_PADDING))
        }
        UpdateStatus.ReadyToInstall -> {
            SettingsDivider()
            SettingsRow(R.drawable.ic_arrow_downward, appBadgeColors(), stringResource(R.string.update_ready_row), stringResource(R.string.update_ready_row_summary), onInstallUpdate)
        }
    }
}

/**
 * En tête de l'accueil : sur quelles grilles on travaille, et le chemin pour en changer. Carte étroite
 * (zoom, police agrandie) : « Changer » passe sous le prénom, qui garderait sinon quelques lettres.
 */
@Composable
private fun OpenProfileCard(name: String, onChange: () -> Unit) {
    val colors = gridBadgeColors()
    Card(colors = CardDefaults.cardColors(containerColor = colors.container, contentColor = colors.content), modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints {
            val isButtonBeside = maxWidth >= PROFILE_CARD_BUTTON_BESIDE_MIN_WIDTH * LocalDensity.current.fontScale.coerceAtLeast(1f)
            Column(modifier = Modifier.padding(PROFILE_CARD_PADDING)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NameBadge(name, BadgeColors(MaterialTheme.colorScheme.surface, colors.content))
                    Spacer(modifier = Modifier.width(PROFILE_CARD_SPACING))
                    // Un seul arrêt TalkBack : « Léo, Utilisateur ouvert ».
                    Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = NAME_MAX_LINES, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.settings_open_profile), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (isButtonBeside) ChangeProfileButton(colors, onChange)
                }
                if (!isButtonBeside) {
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) { ChangeProfileButton(colors, onChange) }
                }
            }
        }
    }
}

/**
 * Qui a ouvert le mode : « Ouvert par Marie », « Ouvert par le calcul », ou rien pour un accompagnant
 * supprimé depuis (la séance continue) ou une liste pas encore lue.
 */
@Composable
private fun caregiverModeOpener(session: CaregiverSession, caregivers: List<Caregiver>?): String? {
    if (session.caregiverId == null) return stringResource(R.string.settings_caregiver_mode_by_calculation)
    val name = session.caregiverName(caregivers) ?: return null
    return stringResource(R.string.settings_caregiver_mode_by, name)
}

/**
 * En tête de l'accueil, aux couleurs de la barre du bas : le mode est ouvert, et la porte pour le
 * quitter, toujours atteignable même quand le prénom de la barre est coupé.
 */
@Composable
private fun CaregiverModeCard(opener: String?, onSignOut: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CaregiverModeBackground, contentColor = CaregiverModeContent),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(PROFILE_CARD_PADDING)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                Icon(painterResource(R.drawable.ic_key), contentDescription = null)
                Spacer(modifier = Modifier.width(PROFILE_CARD_SPACING))
                Column {
                    Text(stringResource(R.string.caregiver_mode_on), style = MaterialTheme.typography.titleMedium)
                    if (opener != null) Text(opener, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onSignOut) {
                    Icon(painterResource(R.drawable.ic_logout), contentDescription = null, tint = CaregiverModeContent)
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.caregiver_mode_sign_out), color = CaregiverModeContent)
                }
            }
        }
    }
}

@Composable
private fun ChangeProfileButton(colors: BadgeColors, onChange: () -> Unit) {
    val changeDescription = stringResource(R.string.settings_change_profile_description)
    TextButton(onClick = onChange) {
        // « Changer » seul ne dit pas quoi, lu par TalkBack ou dit à Voice Access.
        Text(
            text = stringResource(R.string.settings_change_profile),
            color = colors.content,
            modifier = Modifier.clearAndSetSemantics { contentDescription = changeDescription },
        )
    }
}

/** L'utilisateur ouvert, `null` tant qu'il n'est pas connu. */
internal fun ProfilesUiState.openProfile(): Profile? = profiles.firstOrNull { it.id == openProfileId }

/** Le prénom de l'utilisateur ouvert, `null` tant qu'il n'est pas connu. */
internal fun ProfilesUiState.openProfileName(): String? = openProfile()?.name

@Preview
@Composable
private fun SettingsDialogPreview() {
    SettingsDialog(
        page = SettingsPage.Home,
        content = SettingsContent(
            boardName = "Accueil",
            caregiverSession = CaregiverSession(caregiverId = 1),
            screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD), Screen(1000, "Maison", BoardSize.LARGE_CELLS)),
            screensState = ScreensUiState(),
            newScreenSize = BoardSize.STANDARD,
            profiles = ProfilesUiState(persistentListOf(Profile(1, "Léo", isExitLocked = true, voiceName = null, speechRate = SpeechRate.SLOW, theme = ThemeChoice.DARK, clearsSentenceAfterSpeaking = false, returnsHomeAfterFolderWord = false, agreesVerbsWithSubject = false), Profile(2, "Anna", isExitLocked = false, voiceName = null, speechRate = SpeechRate.NORMAL, theme = ThemeChoice.LIGHT, clearsSentenceAfterSpeaking = false, returnsHomeAfterFolderWord = false, agreesVerbsWithSubject = false)), openProfileId = 1),
            voices = persistentListOf(),
            onlineQuestions = OnlineQuestionsSetting(isEnabled = false),
            caregivers = CaregiversUiState(persistentListOf(Caregiver(1, "Marie", codeResetAtMs = null))),
            backup = BackupUiState(),
            isAppPinned = false,
            updateStatus = UpdateStatus.ReadyToInstall,
            preferencesReset = PreferencesReset.None,
        ),
        profileActions = ProfileActions(
            onChosen = {},
            onCreate = {},
            onRename = { _, _ -> },
            onDelete = {},
            onExitLockChanged = { _, _ -> },
            onClearsSentenceChanged = { _, _ -> },
            onReturnsHomeChanged = { _, _ -> },
            onVerbAgreementChanged = { _, _ -> },
            onThemeChosen = { _, _ -> },
        ),
        caregiverActions = CaregiverActions(onSave = { _, _, _ -> }, onDelete = {}),
        screenActions = ScreenActions(onCreate = { _, _, _ -> }, onEdit = { _, _, _ -> }, loadBlockedSizes = { emptyMap() }, onDelete = {}, onMove = { _, _, _ -> }),
        voiceActions = VoiceActions(onChosen = { _, _ -> }, onSpeechRateChosen = { _, _ -> }, onPreview = { _, _, _ -> }, onOnlineQuestionsChanged = {}),
        appsActions = AppsSettingsActions(loadApps = { persistentListOf() }, onAdd = {}, onMinutesChosen = { _, _ -> }, onRemove = {}, onAllowOverlay = {}),
        onPageChosen = {},
        onEditBoards = {},
        backupActions = BackupActions(onSave = {}, onRestore = {}, onRecover = {}),
        onStartUpdate = {},
        onInstallUpdate = {},
        onAcknowledgePreferencesReset = {},
        onClose = {},
        onShare = {},
        onPrint = {},
        onSignOut = {},
    )
}

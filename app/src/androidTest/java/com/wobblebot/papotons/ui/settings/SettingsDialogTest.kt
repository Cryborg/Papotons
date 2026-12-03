package com.wobblebot.papotons.ui.settings

import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.apps.AppsSettingsActions
import com.wobblebot.papotons.backup.BackupActions
import com.wobblebot.papotons.backup.BackupUiState
import com.wobblebot.papotons.caregiver.Caregiver
import com.wobblebot.papotons.caregiver.CaregiverActions
import com.wobblebot.papotons.caregiver.CaregiversUiState
import com.wobblebot.papotons.data.PreferencesReset
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Profile
import com.wobblebot.papotons.domain.Screen
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import com.wobblebot.papotons.speech.VoiceGender
import com.wobblebot.papotons.speech.VoiceOption
import com.wobblebot.papotons.ui.board.CaregiverSession
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import com.wobblebot.papotons.update.UpdateStatus
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

private const val DRAG_STEPS = 10

/** La navigation des Réglages : une ligne ouvre sa page, le vrai retour système revient puis ferme. */
@RunWith(AndroidJUnit4::class)
class SettingsDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun string(id: Int, vararg args: Any) = context.getString(id, *args)

    private var page by mutableStateOf(SettingsPage.Home)
    private var closedCount = 0
    private val exitLockChanges = mutableListOf<Pair<Long, Boolean>>()
    private val sentenceClearingChanges = mutableListOf<Pair<Long, Boolean>>()
    private val homeReturnChanges = mutableListOf<Pair<Long, Boolean>>()
    private val verbAgreementChanges = mutableListOf<Pair<Long, Boolean>>()
    private var shareCount = 0
    private var printCount = 0
    private var signOutCount = 0
    private val leoAndAnna = persistentListOf(Profile(1, "Léo", isExitLocked = true, voiceName = null, speechRate = SpeechRate.NORMAL, theme = ThemeChoice.LIGHT, clearsSentenceAfterSpeaking = false, returnsHomeAfterFolderWord = false, agreesVerbsWithSubject = false), Profile(2, "Anna", isExitLocked = false, voiceName = null, speechRate = SpeechRate.NORMAL, theme = ThemeChoice.LIGHT, clearsSentenceAfterSpeaking = false, returnsHomeAfterFolderWord = false, agreesVerbsWithSubject = false))
    private val screenMoves = mutableListOf<Pair<Long, Int>>()
    private val notMovedCallbacks = mutableListOf<() -> Unit>()
    private val deletedScreens = mutableListOf<Long>()
    private val editedScreens = mutableListOf<Triple<Long, String, BoardSize?>>()
    private var blockedSizes = emptyMap<BoardSize, String>()
    private val createdScreens = mutableListOf<Triple<String, BoardSize, Boolean>>()
    private val homeAndHouse = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD), Screen(1000, "Maison", BoardSize.LARGE_CELLS))
    private var shownScreens by mutableStateOf<ImmutableList<Screen>>(homeAndHouse)
    private var screensState by mutableStateOf(ScreensUiState())
    private var preferencesReset by mutableStateOf(PreferencesReset.None)
    private val acknowledgedResets = mutableListOf<PreferencesReset>()
    private val chosenVoices = mutableListOf<Pair<Long, String?>>()
    private val previewedVoices = mutableListOf<String?>()
    private val chosenSpeechRates = mutableListOf<Pair<Long, SpeechRate>>()
    private val chosenThemes = mutableListOf<Pair<Long, ThemeChoice>>()
    private val previewedSpeechRates = mutableListOf<SpeechRate>()
    private val previewedTexts = mutableListOf<String>()
    private val onlineQuestionsChanges = mutableListOf<Boolean>()
    private val backupCalls = mutableListOf<String>()
    private val frenchVoices = persistentListOf(VoiceOption("fr-a", Locale.FRANCE, isOffline = true), VoiceOption("fr-b", Locale.CANADA_FRENCH, isOffline = true, gender = VoiceGender.Female))

    private fun show(
        caregivers: ImmutableList<Caregiver>? = persistentListOf(),
        screens: ImmutableList<Screen> = homeAndHouse,
        profiles: ProfilesUiState = ProfilesUiState(leoAndAnna, openProfileId = 1),
        isAppPinned: Boolean = false,
        voices: ImmutableList<VoiceOption> = frenchVoices,
        boardName: String? = null,
        caregiverSession: CaregiverSession? = null,
        onlineQuestions: OnlineQuestionsSetting = OnlineQuestionsSetting(isEnabled = false),
        backup: BackupUiState = BackupUiState(hasUnsavedChanges = false),
    ) {
        shownScreens = screens
        composeRule.setContent {
            PapotonsTheme {
                SettingsDialog(
                    page = page,
                    content = SettingsContent(
                        boardName = boardName,
                        caregiverSession = caregiverSession,
                        screens = shownScreens,
                        screensState = screensState,
                        newScreenSize = BoardSize.STANDARD,
                        profiles = profiles,
                        voices = voices,
                        onlineQuestions = onlineQuestions,
                        caregivers = CaregiversUiState(caregivers),
                        backup = backup,
                        isAppPinned = isAppPinned,
                        updateStatus = UpdateStatus.None,
                        preferencesReset = preferencesReset,
                    ),
                    profileActions = ProfileActions(
                        onChosen = {},
                        onCreate = {},
                        onRename = { _, _ -> },
                        onDelete = {},
                        onExitLockChanged = { id, isLocked -> exitLockChanges += id to isLocked },
                        onClearsSentenceChanged = { id, isOn -> sentenceClearingChanges += id to isOn },
                        onReturnsHomeChanged = { id, isOn -> homeReturnChanges += id to isOn },
                        onVerbAgreementChanged = { id, isOn -> verbAgreementChanges += id to isOn },
                        onThemeChosen = { id, theme -> chosenThemes += id to theme },
                    ),
                    caregiverActions = CaregiverActions(onSave = { _, _, _ -> }, onDelete = {}),
                    screenActions = ScreenActions(onCreate = { name, size, withCoreVocabulary -> createdScreens += Triple(name, size, withCoreVocabulary) }, onEdit = { id, name, size -> editedScreens += Triple(id, name, size) }, loadBlockedSizes = { blockedSizes }, onDelete = { deletedScreens += it }, onMove = { id, targetIndex, onNotMoved -> screenMoves += id to targetIndex; notMovedCallbacks += onNotMoved }),
                    voiceActions = VoiceActions(
                        onChosen = { id, name -> chosenVoices += id to name },
                        onSpeechRateChosen = { id, rate -> chosenSpeechRates += id to rate },
                        onPreview = { text, name, rate ->
                            previewedTexts += text
                            previewedVoices += name
                            previewedSpeechRates += rate
                        },
                        onOnlineQuestionsChanged = { onlineQuestionsChanges += it },
                    ),
                    appsActions = AppsSettingsActions(loadApps = { persistentListOf() }, onAdd = {}, onMinutesChosen = { _, _ -> }, onRemove = {}, onAllowOverlay = {}),
                    onPageChosen = { page = it },
                    onEditBoards = {},
                    backupActions = BackupActions(onSave = { backupCalls += "save" }, onRestore = { backupCalls += "restore" }, onRecover = { backupCalls += "recover" }),
                    onStartUpdate = {},
                    onInstallUpdate = {},
                    onAcknowledgePreferencesReset = {
                        acknowledgedResets += it
                        preferencesReset = PreferencesReset.None
                    },
                    onClose = { closedCount++ },
                    onShare = { shareCount++ },
                    onPrint = { printCount++ },
                    onSignOut = { signOutCount++ },
                )
            }
        }
    }

    /** Enregistrer et restaurer sur l'accueil des Réglages ; récupérer seulement s'il y a des copies abîmées. */
    @Test
    fun theBackupActionsSitOnTheSettingsHome() {
        show()

        composeRule.onNodeWithText(string(R.string.backup_recover)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.backup_save)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.backup_restore)).performScrollTo().performClick()
        assertEquals(listOf("save", "restore"), backupCalls)
    }

    @Test
    fun corruptedCopiesBringTheRecoveryAction() {
        show(backup = BackupUiState(hasCorruptedCopies = true, hasUnsavedChanges = false))

        composeRule.onNodeWithText(string(R.string.backup_recover)).performScrollTo().performClick()
        assertEquals(listOf("recover"), backupCalls)
    }

    /** Anna, ouverte, a la seconde voix : l'accueil la nomme, la page la coche, et le choix vise Anna. */
    @Test
    fun theVoicePageChoosesAndPlaysTheVoiceOfTheOpenProfile() {
        val leoAndAnnaWithVoice = persistentListOf(leoAndAnna[0], leoAndAnna[1].copy(voiceName = "fr-b"))
        show(profiles = ProfilesUiState(leoAndAnnaWithVoice, openProfileId = 2))

        composeRule.onNodeWithText(string(R.string.voice_numbered, 2)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.voice_numbered, 2)).assertIsSelected()
        composeRule.onNodeWithText("Canada, voix de femme").assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.voice_automatic)).performClick()
        composeRule.onNodeWithContentDescription(string(R.string.voice_listen_description, string(R.string.voice_numbered, 1))).performClick()

        assertEquals(listOf(2L to null), chosenVoices)
        assertEquals(listOf<String?>("fr-a"), previewedVoices)
        composeRule.onNodeWithText(string(R.string.voice_chosen_missing)).assertDoesNotExist()
    }

    /**
     * Anna, ouverte, parle lentement avec la seconde voix : l'accueil le résume, la page coche « Lente » seule,
     * le choix vise Anna, et chaque essai (d'une voix à sa vitesse, d'un cran avec sa voix) dit sa phrase.
     */
    @Test
    fun theSpeedSectionChoosesAndPlaysTheSpeedOfTheOpenProfile() {
        val anna = leoAndAnna[1].copy(voiceName = "fr-b", speechRate = SpeechRate.SLOW)
        show(profiles = ProfilesUiState(persistentListOf(leoAndAnna[0], anna), openProfileId = 2))

        composeRule.onNodeWithText(string(R.string.voice_summary_with_speech_rate, string(R.string.voice_numbered, 2), string(R.string.speech_rate_slow_in_summary)))
            .performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.speech_rate_slow)).performScrollTo().assertIsSelected()
        composeRule.onNodeWithText(string(R.string.speech_rate_normal)).performScrollTo().assertIsNotSelected()
        composeRule.onNodeWithText(string(R.string.speech_rate_fast)).performScrollTo().assertIsNotSelected().performClick()
        composeRule.onNodeWithContentDescription(string(R.string.voice_listen_description, string(R.string.voice_numbered, 1))).performScrollTo().performClick()
        composeRule.onNodeWithContentDescription(string(R.string.voice_listen_description, string(R.string.speech_rate_very_slow))).performScrollTo().performClick()

        assertEquals(listOf(2L to SpeechRate.FAST), chosenSpeechRates)
        assertEquals(listOf<String?>("fr-a", "fr-b"), previewedVoices)
        assertEquals(listOf(SpeechRate.SLOW, SpeechRate.VERY_SLOW), previewedSpeechRates)
        assertEquals(listOf(string(R.string.voice_sample), string(R.string.speech_rate_sample)), previewedTexts)
    }

    /** Anna, ouverte, est en sombre : l'accueil le résume, la page coche « Sombre » seul, et le choix vise Anna. */
    @Test
    fun theThemePageChoosesTheThemeOfTheOpenProfile() {
        // « Comme la tablette » is offered from Android 10 only.
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val anna = leoAndAnna[1].copy(theme = ThemeChoice.DARK)
        show(profiles = ProfilesUiState(persistentListOf(leoAndAnna[0], anna), openProfileId = 2))

        composeRule.onNodeWithText(string(R.string.settings_theme)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.theme_dark)).performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.settings_theme_of, "Anna")).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.theme_dark)).assertIsSelected()
        composeRule.onNodeWithText(string(R.string.theme_light)).assertIsNotSelected().performClick()
        composeRule.onNodeWithText(string(R.string.theme_system)).assertIsNotSelected().performClick()

        assertEquals(listOf(2L to ThemeChoice.LIGHT, 2L to ThemeChoice.SYSTEM), chosenThemes)
    }

    /** Sans voix listée, la vitesse se choisit quand même, sans rien à écouter. */
    @Test
    fun withoutAnyVoiceListedTheSpeedIsChosenButNotPlayed() {
        page = SettingsPage.Voice
        show(voices = persistentListOf())

        composeRule.onNodeWithText(string(R.string.speech_rate_very_fast)).performScrollTo().performClick()

        assertEquals(listOf(1L to SpeechRate.VERY_FAST), chosenSpeechRates)
        composeRule.onNodeWithContentDescription(string(R.string.voice_listen_description, string(R.string.speech_rate_very_fast))).assertDoesNotExist()
    }

    /** La voix choisie n'est plus installée : « Automatique », qui parle à sa place, est coché, et la page le dit. */
    @Test
    fun aChosenVoiceNoLongerInstalledFallsBackToTheAutomaticVoice() {
        page = SettingsPage.Voice
        show(profiles = ProfilesUiState(persistentListOf(leoAndAnna[0].copy(voiceName = "fr-gone")), openProfileId = 1))

        composeRule.onNodeWithText(string(R.string.voice_automatic)).assertIsSelected()
        composeRule.onNodeWithText(string(R.string.voice_chosen_missing)).assertIsDisplayed()
    }

    /** La voix n'est pas prête : seule « Automatique », sans rien à écouter. */
    @Test
    fun withoutAnyVoiceListedNothingCanBePlayed() {
        page = SettingsPage.Voice
        show(voices = persistentListOf())

        composeRule.onNodeWithText(string(R.string.voice_automatic)).assertIsSelected()
        composeRule.onNodeWithText(string(R.string.voice_none_available)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(string(R.string.voice_listen_description, string(R.string.voice_automatic))).assertDoesNotExist()
    }

    /** Liste vide : rien ne dit si la voix choisie est là, donc ni « Automatique » cochée ni voix annoncée perdue. */
    @Test
    fun aChosenVoiceIsNeitherReplacedNorMissingBeforeTheVoicesAreListed() {
        page = SettingsPage.Voice
        show(profiles = ProfilesUiState(persistentListOf(leoAndAnna[0].copy(voiceName = "fr-b")), openProfileId = 1), voices = persistentListOf())

        composeRule.onNodeWithText(string(R.string.voice_automatic)).assertIsNotSelected()
        composeRule.onNodeWithText(string(R.string.voice_chosen_missing)).assertDoesNotExist()
    }

    /** The online voice is a setting of the tablet: on even while a user's save runs, its failure said below it. */
    @Test
    fun theOnlineQuestionsSwitchTurnsOnAndShowsItsFailure() {
        page = SettingsPage.Voice
        show(
            profiles = ProfilesUiState(leoAndAnna, openProfileId = 1, isWorking = true),
            onlineQuestions = OnlineQuestionsSetting(isEnabled = false, isNotSaved = true),
        )

        composeRule.onNodeWithText(string(R.string.online_questions)).performScrollTo().assertIsOff().assertIsEnabled().performClick()
        composeRule.onNodeWithText(string(R.string.online_questions_not_saved)).performScrollTo().assertIsDisplayed()

        assertEquals(listOf(true), onlineQuestionsChanges)
    }

    @Test
    fun aSavedOnlineQuestionsSwitchSaysNoFailure() {
        page = SettingsPage.Voice
        show(onlineQuestions = OnlineQuestionsSetting(isEnabled = true))

        composeRule.onNodeWithText(string(R.string.online_questions)).performScrollTo().assertIsOn()
        composeRule.onNodeWithText(string(R.string.online_questions_not_saved)).assertDoesNotExist()
    }

    /** Anna, ouverte, n'est pas protégée ; Léo, premier de la liste, l'est : la ligne suit l'utilisatrice ouverte. */
    @Test
    fun theExitLockRowTogglesTheOpenProfile() {
        show(profiles = ProfilesUiState(leoAndAnna, openProfileId = 2))

        composeRule.onNodeWithText(string(R.string.settings_exit_lock)).assertIsOff().performClick()

        assertEquals(listOf(2L to true), exitLockChanges)
        // Anna n'est pas protégée : pas d'avertissement d'épinglage.
        composeRule.onNodeWithText(string(R.string.settings_exit_lock_not_pinned)).assertDoesNotExist()
    }

    @Test
    fun theSentenceClearingRowTogglesTheOpenProfileAndShowsOnlyItsOwnFailure() {
        show(profiles = ProfilesUiState(leoAndAnna, openProfileId = 2, failure = ProfileFailure.SentenceClearingNotSaved))

        composeRule.onNodeWithText(string(R.string.settings_clears_sentence)).assertIsOff().performClick()

        assertEquals(listOf(2L to true), sentenceClearingChanges)
        composeRule.onAllNodesWithText(string(R.string.profile_option_not_saved)).assertCountEquals(1)
    }

    @Test
    fun theHomeReturnRowTogglesTheOpenProfile() {
        show(profiles = ProfilesUiState(leoAndAnna, openProfileId = 2))

        composeRule.onNodeWithText(string(R.string.settings_returns_home)).performScrollTo().assertIsOff().performClick()

        assertEquals(listOf(2L to true), homeReturnChanges)
    }

    @Test
    fun theVerbAgreementRowTogglesTheOpenProfile() {
        // On for Léo only: a switch reading another user, or another option, would show on.
        val leoAgrees = leoAndAnna.map { if (it.id == 1L) it.copy(agreesVerbsWithSubject = true) else it }.toPersistentList()
        show(profiles = ProfilesUiState(leoAgrees, openProfileId = 2))

        composeRule.onNodeWithText(string(R.string.settings_agrees_verbs)).performScrollTo().assertIsOff().performClick()

        assertEquals(listOf(2L to true), verbAgreementChanges)
        assertEquals(emptyList<Pair<Long, Boolean>>(), homeReturnChanges)
    }

    /** Coché ne veut pas dire épinglé : l'adulte le lit sous l'option. */
    @Test
    fun aLockedProfileWhoseAppIsNotPinnedSaysSo() {
        show()

        composeRule.onNodeWithText(string(R.string.settings_exit_lock_not_pinned)).assertIsDisplayed()
    }

    @Test
    fun aPinnedAppHasNoWarning() {
        show(isAppPinned = true)

        composeRule.onNodeWithText(string(R.string.settings_exit_lock)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.settings_exit_lock_not_pinned)).assertDoesNotExist()
    }

    @Test
    fun theExitLockRowWaitsForTheOpenProfile() {
        show(profiles = ProfilesUiState(leoAndAnna, openProfileId = null))
        composeRule.onNodeWithText(string(R.string.settings_exit_lock)).assertDoesNotExist()
    }

    @Test
    fun theExitLockRowIsDisabledWhileAWriteRunsAndShowsItsFailure() {
        show(profiles = ProfilesUiState(leoAndAnna, openProfileId = 1, isWorking = true, failure = ProfileFailure.ExitLockNotSaved))

        composeRule.onNodeWithText(string(R.string.settings_exit_lock)).assertIsOn().assertIsNotEnabled().performClick()
        composeRule.onNodeWithText(string(R.string.profile_option_not_saved)).assertIsDisplayed()
        assertEquals(emptyList<Pair<Long, Boolean>>(), exitLockChanges)
    }

    /** Un échec de la page des utilisateurs reste sur sa page : l'accueil n'affiche que celui de l'option. */
    @Test
    fun theHomeShowsOnlyTheExitLockFailure() {
        show(profiles = ProfilesUiState(leoAndAnna, openProfileId = 1, failure = ProfileFailure.NotRenamed))

        composeRule.onNodeWithText(string(R.string.profile_not_renamed)).assertDoesNotExist()
    }

    /** L'échec de l'option a son message sur l'accueil, pas en double sur la page des utilisateurs. */
    @Test
    fun theProfilesPageLeavesTheExitLockFailureToTheHome() {
        page = SettingsPage.Profiles
        show(profiles = ProfilesUiState(leoAndAnna, openProfileId = 1, failure = ProfileFailure.ExitLockNotSaved))

        composeRule.onNodeWithText(string(R.string.profile_add)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.profile_option_not_saved)).assertDoesNotExist()
    }

    @Test
    fun aRowOpensItsPageAndBackComesHomeThenCloses() {
        show()

        composeRule.onNodeWithText(string(R.string.settings_profiles)).performScrollTo().performClick()
        assertEquals(SettingsPage.Profiles, page)
        composeRule.onNodeWithText(string(R.string.profile_add)).assertIsDisplayed()

        Espresso.pressBack()
        composeRule.waitForIdle()
        assertEquals(SettingsPage.Home, page)
        assertEquals(0, closedCount)

        Espresso.pressBack()
        composeRule.waitForIdle()
        assertEquals(1, closedCount)
    }

    /** La modale d'un utilisateur prend le retour d'abord : on reste sur la page Utilisateurs. */
    @Test
    fun backClosesADialogOpenedFromAPageWithoutLeavingThePage() {
        page = SettingsPage.Profiles
        show()

        composeRule.onNodeWithContentDescription(string(R.string.profile_edit_description, "Anna")).performClick()
        composeRule.onNodeWithText(string(R.string.profile_edit_title)).assertIsDisplayed()
        Espresso.pressBack()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(string(R.string.profile_edit_title)).assertDoesNotExist()
        assertEquals(SettingsPage.Profiles, page)
    }

    @Test
    fun theCaregiversSummarySaysNoneOnlyOnceTheListIsRead() {
        show(caregivers = null)
        composeRule.onNodeWithText(string(R.string.settings_caregivers)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.settings_caregivers_summary_none)).assertDoesNotExist()
    }

    @Test
    fun withoutCaregiverTheSummarySaysTheSettingsAreOnlyGuardedByASum() {
        show(caregivers = persistentListOf())
        composeRule.onNodeWithText(string(R.string.settings_caregivers_summary_none)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun lostCaregiversAreSaidOnTheHomeUntilAcknowledged() {
        preferencesReset = PreferencesReset.Caregivers
        show()
        composeRule.onNodeWithText(string(R.string.preferences_reset_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.preferences_reset_caregivers)).assertIsDisplayed()

        composeRule.onNodeWithText(string(R.string.preferences_reset_acknowledge)).performClick()

        composeRule.onNodeWithText(string(R.string.preferences_reset_title)).assertDoesNotExist()
        assertEquals(listOf(PreferencesReset.Caregivers), acknowledgedResets)
    }

    @Test
    fun resetSettingsAreSaidWithTheirOwnText() {
        preferencesReset = PreferencesReset.Settings
        show()
        composeRule.onNodeWithText(string(R.string.preferences_reset_settings)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.preferences_reset_caregivers)).assertDoesNotExist()
    }

    @Test
    fun nothingIsSaidWhileNoPreferencesWereReset() {
        show()
        composeRule.onNodeWithText(string(R.string.preferences_reset_title)).assertDoesNotExist()
    }

    @Test
    fun theHomeSaysWhoseGridsAreOpen() {
        show()
        composeRule.onNodeWithText(string(R.string.settings_section_grids_of, "Léo")).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.settings_open_profile)).assertIsDisplayed()
    }

    @Test
    fun theScreensRowNamesTheScreensAndOpensTheirPage() {
        show()

        composeRule.onNodeWithText("Accueil, Maison").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.settings_screens)).performScrollTo().performClick()

        assertEquals(SettingsPage.Screens, page)
        composeRule.onNodeWithText(string(R.string.screen_add)).assertIsDisplayed()
    }

    private fun moveActions(screenName: String): List<CustomAccessibilityAction> =
        composeRule.onNodeWithText(screenName).fetchSemanticsNode().config.getOrElse(SemanticsActions.CustomActions) { emptyList() }

    private fun runMoveAction(screenName: String, label: String): Boolean {
        val action = moveActions(screenName).single { it.label == label }
        var isDone = false
        composeRule.runOnUiThread { isDone = action.action() }
        composeRule.waitForIdle()
        return isDone
    }

    /** Monter et Descendre : des actions du nom pour TalkBack et le contacteur, seulement vers un vrai voisin. */
    @Test
    fun theScreensPageOffersMoveActionsOnlyTowardARealNeighbor() {
        page = SettingsPage.Screens
        show()
        val upHouse = string(R.string.screen_move_up_description, "Maison")

        assertEquals(listOf(string(R.string.screen_move_down_description, "Accueil")), moveActions("Accueil").map { it.label })
        assertEquals(listOf(upHouse), moveActions("Maison").map { it.label })
        assertTrue(runMoveAction("Maison", upHouse))

        assertEquals(listOf(1000L to 0), screenMoves)
        composeRule.onNodeWithText(string(R.string.screen_first)).assertIsDisplayed()
    }

    /** Trois écrans : les actions visent le rang voisin, pas le premier ni le dernier. */
    @Test
    fun theMoveActionsOfAMiddleScreenTargetItsNeighborRanks() {
        page = SettingsPage.Screens
        show(screens = persistentListOf(homeAndHouse[0], homeAndHouse[1], Screen(2000, "École", BoardSize.MEDIUM)))

        assertTrue(runMoveAction("Maison", string(R.string.screen_move_down_description, "Maison")))
        composeRule.runOnIdle { notMovedCallbacks.last()() }
        assertTrue(runMoveAction("École", string(R.string.screen_move_up_description, "École")))

        assertEquals(listOf(1000L to 2, 2000L to 1), screenMoves)
    }

    /** Après un déplacement, les actions attendent le nouvel ordre : la seconde ne part pas des rangs d'avant. */
    @Test
    fun theMovesWaitForTheNewOrderAfterAMove() {
        page = SettingsPage.Screens
        show()
        val upHouse = string(R.string.screen_move_up_description, "Maison")

        assertTrue(runMoveAction("Maison", upHouse))
        assertTrue(moveActions("Maison").isEmpty())
        assertEquals(listOf(1000L to 0), screenMoves)

        shownScreens = persistentListOf(homeAndHouse[1], homeAndHouse[0])
        assertTrue(runMoveAction("Maison", string(R.string.screen_move_down_description, "Maison")))

        assertEquals(listOf(1000L to 0, 1000L to 1), screenMoves)
    }

    /** Un déplacement refusé ne change pas l'ordre : les actions reviennent pour réessayer. */
    @Test
    fun theMovesComeBackAfterAFailedMove() {
        page = SettingsPage.Screens
        show()
        val upHouse = string(R.string.screen_move_up_description, "Maison")
        assertTrue(runMoveAction("Maison", upHouse))

        assertTrue(moveActions("Maison").isEmpty())

        composeRule.runOnIdle { notMovedCallbacks.last()() }
        assertTrue(runMoveAction("Maison", upHouse))
        // Second failure in a row, with no state in between: the failure alone gives the actions back.
        assertTrue(moveActions("Maison").isEmpty())
        composeRule.runOnIdle { notMovedCallbacks.last()() }
        assertTrue(runMoveAction("Maison", upHouse))
    }

    private fun dragFirstHandle(by: Dp) {
        val distance = with(composeRule.density) { by.toPx() }
        composeRule.onAllNodesWithTag(SCREEN_DRAG_HANDLE_TAG)[0].performTouchInput {
            down(center)
            repeat(DRAG_STEPS) { moveBy(Offset(0f, distance / DRAG_STEPS)) }
            up()
        }
        composeRule.waitForIdle()
    }

    /** La poignée prend le geste avant le défilement de la page : le premier écran, tiré sous le second, prend son rang. */
    @Test
    fun aScreenDraggedByItsHandleBelowTheNextTakesItsRank() {
        page = SettingsPage.Screens
        show()

        dragFirstHandle(by = 200.dp)

        assertEquals(listOf(1L to 1), screenMoves)
    }

    @Test
    fun aShortDragMovesNothing() {
        page = SettingsPage.Screens
        show()

        dragFirstHandle(by = 8.dp)

        assertEquals(emptyList<Pair<Long, Int>>(), screenMoves)
    }

    /** Supprimer, sur la ligne, passe par une confirmation : « Annuler » ne supprime rien. */
    @Test
    fun theDeletionOfAScreenWaitsForConfirmation() {
        page = SettingsPage.Screens
        show()
        val confirmText = string(R.string.screen_delete_confirm_text)
        val deleteHouse = string(R.string.screen_delete_description, "Maison")

        composeRule.onNodeWithContentDescription(deleteHouse).performClick()
        composeRule.onNodeWithText(confirmText).assertIsDisplayed()
        assertEquals(emptyList<Long>(), deletedScreens)

        composeRule.onNodeWithText(string(R.string.screen_cancel)).performClick()
        assertEquals(emptyList<Long>(), deletedScreens)
        composeRule.onNodeWithContentDescription(deleteHouse).performClick()
        composeRule.onNodeWithText(string(R.string.screen_delete)).performClick()

        assertEquals(listOf(1000L), deletedScreens)
    }

    /**
     * La taille choisie dans la modale arrive à la création, pas la présélection ; Entrée ne crée rien ;
     * sans toucher la case, l'écran est vide.
     */
    @Test
    fun aNewScreenIsCreatedWithTheChosenSizeOnlyByCreate() {
        page = SettingsPage.Screens
        show()

        composeRule.onNodeWithText(string(R.string.screen_add)).performClick()
        composeRule.onNodeWithText(string(R.string.screen_name)).performTextInput("École")
        composeRule.onNodeWithText(string(R.string.screen_name)).performImeAction()
        assertEquals(emptyList<Triple<String, BoardSize, Boolean>>(), createdScreens)
        // The dialog's card, not the screen row behind it, which shows the same title. The dimensions are
        // written out: composed from the size, rows then columns.
        composeRule.onNode(hasText("Grandes cases (3\u00A0×\u00A04)") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.screen_create)).performClick()

        assertEquals(listOf(Triple("École", BoardSize.LARGE_CELLS, false)), createdScreens)
    }

    private fun sizeCard(title: String) = composeRule.onNode(hasText(title) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))

    /** La modale d'un écran coche sa taille, grise celle où il ne tient pas en nommant la grille qui l'en empêche, et envoie la taille choisie. */
    @Test
    fun theScreenDialogChangesTheSizeOnlyToOneThatFits() {
        page = SettingsPage.Screens
        blockedSizes = mapOf(BoardSize.LARGE_CELLS to "Repas")
        show()

        composeRule.onNodeWithContentDescription(string(R.string.screen_edit_description, "Accueil")).performClick()

        sizeCard("Standard (7\u00A0×\u00A08)").performScrollTo().assertIsSelected()
        sizeCard("Grandes cases (3\u00A0×\u00A04)").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText(string(R.string.board_size_blocked, "Repas")).assertExists()
        sizeCard("Moyennes (5\u00A0×\u00A06)").performScrollTo().performClick()
        composeRule.onNodeWithText(string(R.string.screen_save)).performClick()

        assertEquals(listOf(Triple(1L, "Accueil", BoardSize.MEDIUM)), editedScreens)
    }

    /** Renommer seulement n'envoie pas de taille ; un écran de taille non reconnue n'en coche aucune, et rien d'inchangé ne part. */
    @Test
    fun aRenameSendsNoSizeAndAnUnknownSizeIsLeftAlone() {
        page = SettingsPage.Screens
        show(screens = persistentListOf(homeAndHouse[0], Screen(5, "Ancien", size = null)))

        composeRule.onNodeWithContentDescription(string(R.string.screen_edit_description, "Ancien")).performClick()
        BoardSize.entries.forEach { size ->
            composeRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))[size.ordinal].assertIsNotSelected()
        }
        composeRule.onNodeWithText(string(R.string.screen_save)).performClick()
        assertEquals(emptyList<Triple<Long, String, BoardSize?>>(), editedScreens)

        composeRule.onNodeWithContentDescription(string(R.string.screen_edit_description, "Accueil")).performClick()
        composeRule.onNodeWithText(string(R.string.screen_name)).performTextReplacement("Maison de Léo")
        composeRule.onNodeWithText(string(R.string.screen_save)).performClick()

        assertEquals(listOf(Triple(1L, "Maison de Léo", null)), editedScreens)
    }

    /** Toute la ligne coche « Partir du vocabulaire de base », et le choix arrive à la création. */
    @Test
    fun aNewScreenGetsTheCoreVocabularyOnlyWhenChecked() {
        page = SettingsPage.Screens
        show()

        composeRule.onNodeWithText(string(R.string.screen_add)).performClick()
        composeRule.onNodeWithText(string(R.string.screen_name)).performTextInput("Maison")
        val choice = composeRule.onNode(
            hasText(string(R.string.screen_core_vocabulary)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox),
        )
        choice.performScrollTo().assertIsOff()
        choice.performClick().assertIsOn()
        composeRule.onNodeWithText(string(R.string.screen_create)).performClick()

        assertEquals(listOf(Triple("Maison", BoardSize.STANDARD, true)), createdScreens)
    }

    /** Il faut un écran pour parler : « Supprimer » du dernier reste, grisé, et la modale n'en a plus. */
    @Test
    fun theLastScreenCannotBeDeleted() {
        page = SettingsPage.Screens
        show(screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD)))

        composeRule.onNodeWithContentDescription(string(R.string.screen_delete_description, "Accueil")).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription(string(R.string.screen_edit_description, "Accueil")).performClick()

        composeRule.onNodeWithText(string(R.string.screen_edit_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.screen_delete)).assertDoesNotExist()
    }

    @Test
    fun theShownBoardCanBeSharedAndPrinted() {
        show(boardName = "Maison", caregiverSession = CaregiverSession(caregiverId = null))

        composeRule.onNodeWithText(context.getString(R.string.settings_section_this_board, "Maison")).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.share_open)).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.print_open)).performScrollTo().performClick()

        assertEquals(1, shareCount)
        assertEquals(1, printCount)
    }

    @Test
    fun beforeTheBoardIsReadNeitherShareNorPrintIsOffered() {
        show(boardName = null, caregiverSession = CaregiverSession(caregiverId = null))

        composeRule.onNodeWithText(context.getString(R.string.share_open)).assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.print_open)).assertDoesNotExist()
    }

    /** Ids asymétriques : la carte nomme l'accompagnant de la séance, pas le premier de la liste. */
    @Test
    fun theCaregiverModeCardNamesWhoOpenedItAndLeavesTheMode() {
        val paul = Caregiver(3, "Paul", codeResetAtMs = null)
        val marie = Caregiver(7, "Marie", codeResetAtMs = null)
        show(caregivers = persistentListOf(paul, marie), caregiverSession = CaregiverSession(marie.id))

        composeRule.onNodeWithText(context.getString(R.string.settings_caregiver_mode_by, marie.name)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.caregiver_mode_sign_out)).performClick()

        assertEquals(1, signOutCount)
    }

    @Test
    fun theCaregiverModeCardSaysWhenTheCalculationOpenedIt() {
        show(caregiverSession = CaregiverSession(caregiverId = null))

        composeRule.onNodeWithText(context.getString(R.string.settings_caregiver_mode_by_calculation)).assertExists()
    }

    @Test
    fun aDeletedCaregiverLeavesTheCardWithoutAName() {
        // Paul stays, Marie (7) is gone: the card must not fall back on whoever is left. Checked on the
        // card alone, since the Caregivers row of the same page still lists Paul.
        show(caregivers = persistentListOf(Caregiver(3, "Paul", codeResetAtMs = null)), caregiverSession = CaregiverSession(caregiverId = 7))
        val modeOn = context.getString(R.string.caregiver_mode_on)

        composeRule.onNodeWithText(modeOn).assert(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString(modeOn))))
    }
}

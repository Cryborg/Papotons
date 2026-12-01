package com.wobblebot.papotons.ui.board

import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.apps.AppLaunch
import com.wobblebot.papotons.apps.AppsViewModel
import com.wobblebot.papotons.apps.MILLIS_PER_MINUTE
import com.wobblebot.papotons.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

private const val CAREGIVER_ID = 2L

/**
 * La tablette rendue à l'enfant n'est jamais en édition ni dans les Réglages : un vrai départ de
 * l'appli les ferme, une rotation (recréation de l'activité) les garde. Sur l'émulateur seulement : l'appli réelle se lance.
 */
@RunWith(AndroidJUnit4::class)
class EditModeLifecycleTest {
    private fun ActivityScenario<MainActivity>.boardViewModel(): BoardViewModel {
        lateinit var viewModel: BoardViewModel
        onActivity { viewModel = ViewModelProvider(it)[BoardViewModel::class.java] }
        return viewModel
    }

    /** L'état suivi par l'écran ; lu au premier plan, quand l'écran le collecte. */
    private fun ActivityScenario<MainActivity>.isEditing(): Boolean {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        return boardViewModel().uiState.value.isEditing
    }

    private fun ActivityScenario<MainActivity>.isCaregiverMode(): Boolean {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        return boardViewModel().uiState.value.isCaregiverMode
    }

    @Test
    fun leavingTheAppEndsTheEditAndTheCaregiverModeButARotationKeepsThem() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                val viewModel = ViewModelProvider(it)[BoardViewModel::class.java]
                viewModel.onCaregiverSignedIn(CAREGIVER_ID)
                viewModel.onStartEditing()
            }
            assertTrue(scenario.isEditing())

            scenario.recreate()
            assertTrue("a rotation must keep the edit mode", scenario.isEditing())
            assertTrue("a rotation must keep the caregiver mode", scenario.isCaregiverMode())

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertFalse("leaving the app must end the edit mode", scenario.isEditing())
            assertFalse("leaving the app must end the caregiver mode", scenario.isCaregiverMode())
        }
    }

    private fun ActivityScenario<MainActivity>.isSettingsOpen(): Boolean {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        return boardViewModel().uiState.value.isSettingsOpen
    }

    @Test
    fun leavingTheAppClosesTheSettingsButARotationKeepsThem() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                val viewModel = ViewModelProvider(it)[BoardViewModel::class.java]
                viewModel.onCaregiverSignedIn(CAREGIVER_ID)
                viewModel.onSettingsRequested()
            }
            assertTrue(scenario.isSettingsOpen())

            scenario.recreate()
            assertTrue("a rotation must keep the settings open", scenario.isSettingsOpen())

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertFalse("leaving the app must close the settings", scenario.isSettingsOpen())
        }
    }

    @Test
    fun waitingForTheOverlayPermissionPageKeepsTheEditOnce() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                val viewModel = ViewModelProvider(it)[BoardViewModel::class.java]
                viewModel.onCaregiverSignedIn(CAREGIVER_ID)
                viewModel.onStartEditing()
                viewModel.onOverlayPermissionRequested()
            }

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertTrue("the permission page must not end the edit mode", scenario.isEditing())

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            assertFalse("once back, a real departure ends the edit mode", scenario.isEditing())
        }
    }

    @Test
    fun comingBackToPapotonsEndsTheAppTime() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var appsViewModel: AppsViewModel
            scenario.onActivity { appsViewModel = ViewModelProvider(it)[AppsViewModel::class.java] }
            assertTrue(appsViewModel.session.start(testLaunch(), durationMs = 15 * MILLIS_PER_MINUTE, nowMs = SystemClock.elapsedRealtime()))

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()

            assertFalse(appsViewModel.session.isRunning)
        }
    }

    /** Today's day: another one would erase the counts of the real app on the emulator. */
    private fun testLaunch() = AppLaunch(profileId = 1, packageName = "com.example.test", day = LocalDate.now().toEpochDay())
}

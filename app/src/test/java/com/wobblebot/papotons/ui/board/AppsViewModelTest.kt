package com.wobblebot.papotons.ui.board

import android.content.Context
import android.content.Intent
import com.wobblebot.papotons.apps.AppAvailability
import com.wobblebot.papotons.apps.AppSession
import com.wobblebot.papotons.apps.InstalledApps
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.ProfileAppEntity
import com.wobblebot.papotons.domain.AppLink
import com.wobblebot.papotons.domain.DEFAULT_APP_MINUTES
import com.wobblebot.papotons.domain.MAX_APPS_PER_PROFILE
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import java.io.File

private val PAINT = AppLink("org.zebra.paint", 5)
private val GAME = AppLink("com.example.game", 20)

@OptIn(ExperimentalCoroutinesApi::class)
class AppsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { filesDir } answers { File("build/tmp/no-files") }
    }
    private val dao = FakeBoardDao()
    private val repository = BoardRepository(dao, FakePreferences(), context)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(): AppsViewModel = AppsViewModel(repository, mockk(relaxed = true), AppSession()).also { viewModel ->
        backgroundScope.launch { viewModel.uiState.collect {} }
    }

    private fun appsOf(profileId: Long) = dao.apps.value.filter { it.profileId == profileId }.sortedBy { it.position }.map { AppLink(it.packageName, it.minutes) }

    /** Léo (ouvert) a deux applis, Anna une, au même paquet que la seconde de Léo. */
    private suspend fun twoProfilesWithApps(): Long {
        repository.ensureHomeBoard()
        val anna = repository.createProfile("Anna")
        repository.addApp(FIRST_PROFILE_ID, PAINT)
        repository.addApp(FIRST_PROFILE_ID, GAME)
        repository.addApp(anna, GAME.copy(minutes = 45))
        return anna
    }

    @Test
    fun `the list is the one of the open profile, and follows a switch`() = runTest(dispatcher) {
        val anna = twoProfilesWithApps()
        val viewModel = viewModel()

        assertEquals(listOf(PAINT, GAME), viewModel.uiState.value.apps)

        repository.switchProfile(anna)

        assertEquals(listOf(GAME.copy(minutes = 45)), viewModel.uiState.value.apps)
    }

    @Test
    fun `an added app goes to the open profile, with the default time`() = runTest(dispatcher) {
        val anna = twoProfilesWithApps()
        repository.switchProfile(anna)
        val viewModel = viewModel()

        viewModel.onAdd(PAINT.packageName)

        assertEquals(listOf(GAME.copy(minutes = 45), PAINT.copy(minutes = DEFAULT_APP_MINUTES)), appsOf(anna))
        assertEquals(listOf(PAINT, GAME), appsOf(FIRST_PROFILE_ID))
        assertNull(viewModel.uiState.value.failure)
    }

    @Test
    fun `a new time changes only the app of the open profile`() = runTest(dispatcher) {
        val anna = twoProfilesWithApps()
        repository.switchProfile(anna)
        val viewModel = viewModel()

        viewModel.onMinutesChosen(GAME.copy(minutes = 45), 30)

        assertEquals(listOf(GAME.copy(minutes = 30)), appsOf(anna))
        assertEquals(listOf(PAINT, GAME), appsOf(FIRST_PROFILE_ID))
    }

    @Test
    fun `a removed app leaves the open profile only`() = runTest(dispatcher) {
        val anna = twoProfilesWithApps()
        repository.switchProfile(anna)
        val viewModel = viewModel()

        viewModel.onRemove(GAME.packageName)

        assertEquals(emptyList<AppLink>(), appsOf(anna))
        assertEquals(listOf(PAINT, GAME), appsOf(FIRST_PROFILE_ID))
    }

    @Test
    fun `a write that fails is shown, until the settings open again`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val viewModel = viewModel()
        dao.apps.value = (0 until MAX_APPS_PER_PROFILE).map { ProfileAppEntity(profileId = FIRST_PROFILE_ID, packageName = "com.example.app$it", minutes = 15, position = it) }

        viewModel.onAdd(PAINT.packageName)

        assertEquals(AppsFailure.NotSaved, viewModel.uiState.value.failure)
        viewModel.onShown()
        assertNull(viewModel.uiState.value.failure)
    }

    private fun TestScope.launcher(availabilityOfEveryApp: AppAvailability, intent: Intent, session: AppSession = AppSession()): AppsViewModel {
        val installedApps = mockk<InstalledApps> {
            every { availability(any()) } returns availabilityOfEveryApp
            every { launchIntent(any()) } returns intent
        }
        return AppsViewModel(repository, installedApps, session).also { viewModel -> backgroundScope.launch { viewModel.uiState.collect {} } }
    }

    @Test
    fun `an available app opens when no session runs`() = runTest(dispatcher) {
        val intent = mockk<Intent>()

        assertSame(intent, launcher(AppAvailability.Available, intent).launchIntent(GAME))
    }

    @Test
    fun `no app opens while a session runs`() = runTest(dispatcher) {
        val session = AppSession().apply { start(minutes = 5, nowMs = 0) }

        assertNull(launcher(AppAvailability.Available, mockk(), session).launchIntent(GAME))
    }

    @Test
    fun `an unavailable app never opens, whatever the reason`() = runTest(dispatcher) {
        AppAvailability.entries.filter { it != AppAvailability.Available }.forEach { reason ->
            assertNull(reason.name, launcher(reason, mockk()).launchIntent(GAME))
        }
    }
}

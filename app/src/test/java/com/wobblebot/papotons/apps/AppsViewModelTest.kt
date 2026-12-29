package com.wobblebot.papotons.apps

import android.content.Context
import android.content.Intent
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.board.TABLET_SMALLEST_WIDTH_DP
import com.wobblebot.papotons.data.board.deviceResources
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.ProfileAppEntity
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
private const val TODAY = 20_000L

@OptIn(ExperimentalCoroutinesApi::class)
class AppsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { resources } returns deviceResources(TABLET_SMALLEST_WIDTH_DP)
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

    private val usage = AppUsageStore(FakePreferences())

    private fun TestScope.viewModel(): AppsViewModel = AppsViewModel(repository, mockk(relaxed = true), usage, AppSession(usage)).also { viewModel ->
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

    private suspend fun TestScope.launcher(availabilityOfEveryApp: AppAvailability, intent: Intent, session: AppSession = AppSession(usage)): AppsViewModel {
        repository.ensureHomeBoard()
        repository.addApp(FIRST_PROFILE_ID, GAME)
        val installedApps = mockk<InstalledApps> {
            every { availability(any()) } returns availabilityOfEveryApp
            every { launchIntent(any()) } returns intent
        }
        return AppsViewModel(repository, installedApps, usage, session).also { viewModel ->
            viewModel.currentDay = { TODAY }
            viewModel.onMenuOpened()
            backgroundScope.launch { viewModel.uiState.collect {} }
        }
    }

    @Test
    fun `an available app opens when no session runs, for its whole daily time`() = runTest(dispatcher) {
        val intent = mockk<Intent>()

        val planned = launcher(AppAvailability.Available, intent).plannedLaunch(GAME)

        assertSame(intent, planned?.intent)
        assertEquals(AppLaunch(FIRST_PROFILE_ID, GAME.packageName, TODAY), planned?.launch)
        assertEquals(GAME.minutes * MILLIS_PER_MINUTE, planned?.durationMs)
    }

    @Test
    fun `an app opens for the time it has left today, shown in the menu too`() = runTest(dispatcher) {
        val viewModel = launcher(AppAvailability.Available, mockk())
        usage.reserve(AppLaunch(FIRST_PROFILE_ID, GAME.packageName, TODAY), durationMs = 6 * MILLIS_PER_MINUTE)

        assertEquals(14 * MILLIS_PER_MINUTE, viewModel.plannedLaunch(GAME)?.durationMs)
        assertEquals(14 * MILLIS_PER_MINUTE, viewModel.uiState.value.remainingMs(GAME))
    }

    @Test
    fun `an app without time left today does not open`() = runTest(dispatcher) {
        val viewModel = launcher(AppAvailability.Available, mockk())
        usage.reserve(AppLaunch(FIRST_PROFILE_ID, GAME.packageName, TODAY), durationMs = GAME.minutes * MILLIS_PER_MINUTE)

        assertNull(viewModel.plannedLaunch(GAME))
    }

    @Test
    fun `past midnight, the time is back without any write`() = runTest(dispatcher) {
        val viewModel = launcher(AppAvailability.Available, mockk())
        usage.reserve(AppLaunch(FIRST_PROFILE_ID, GAME.packageName, TODAY), durationMs = GAME.minutes * MILLIS_PER_MINUTE)
        assertEquals(0L, viewModel.uiState.value.remainingMs(GAME))

        viewModel.currentDay = { TODAY + 1 }
        viewModel.onMenuOpened()

        assertEquals(GAME.minutes * MILLIS_PER_MINUTE, viewModel.uiState.value.remainingMs(GAME))
        assertEquals(AppLaunch(FIRST_PROFILE_ID, GAME.packageName, TODAY + 1), viewModel.plannedLaunch(GAME)?.launch)
    }

    /** The menu stayed open across midnight: the launch reads the day again, not the one shown. */
    @Test
    fun `past midnight with the menu still open, the launch gets the new day's whole time`() = runTest(dispatcher) {
        val viewModel = launcher(AppAvailability.Available, mockk())
        usage.reserve(AppLaunch(FIRST_PROFILE_ID, GAME.packageName, TODAY), durationMs = GAME.minutes * MILLIS_PER_MINUTE)

        viewModel.currentDay = { TODAY + 1 }
        val planned = viewModel.plannedLaunch(GAME)

        assertEquals(GAME.minutes * MILLIS_PER_MINUTE, planned?.durationMs)
        assertEquals(TODAY + 1, planned?.launch?.day)
    }

    @Test
    fun `no app opens while a session runs`() = runTest(dispatcher) {
        val session = AppSession(usage).apply { start(AppLaunch(FIRST_PROFILE_ID, PAINT.packageName, TODAY), durationMs = MILLIS_PER_MINUTE, nowMs = 0) }

        assertNull(launcher(AppAvailability.Available, mockk(), session).plannedLaunch(GAME))
    }

    @Test
    fun `an unavailable app never opens, whatever the reason`() = runTest(dispatcher) {
        AppAvailability.entries.filter { it != AppAvailability.Available }.forEach { reason ->
            assertNull(reason.name, launcher(reason, mockk()).plannedLaunch(GAME))
        }
    }
}

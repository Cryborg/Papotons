package com.wobblebot.papotons.ui.board

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.board.deviceResources
import com.wobblebot.papotons.data.board.TABLET_SMALLEST_WIDTH_DP
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.grammar.Conjugations
import com.wobblebot.papotons.grammar.FakeConjugations
import com.wobblebot.papotons.speech.OnlineQuestionsStore
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import java.io.File

/** A repository on [dao] whose file work runs on [dispatcher], with no file to read. */
internal fun fixtureRepository(dao: FakeBoardDao, dispatcher: TestDispatcher): BoardRepository {
    val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { resources } returns deviceResources(TABLET_SMALLEST_WIDTH_DP)
        every { filesDir } answers { File("build/tmp/no-files") }
    }
    return BoardRepository(dao, FakePreferences(), context).also { it.fileDispatcher = dispatcher }
}

/** A board on [repository], its state collected as the screen would. */
internal fun TestScope.startBoardViewModel(
    repository: BoardRepository,
    speaker: FakeSpeaker,
    conjugations: Conjugations = FakeConjugations(),
): BoardViewModel {
    val viewModel = BoardViewModel(
        repository,
        speaker,
        FakeMediaVolume(),
        FakeArasaacClient(),
        FakePictogramStore(),
        FakePhotoStore(),
        conjugations,
        OnlineQuestionsStore(FakePreferences()),
        SavedStateHandle(),
    )
    backgroundScope.launch { viewModel.uiState.collect {} }
    return viewModel
}

internal fun BoardViewModel.shownCell(label: String): Cell = checkNotNull(uiState.value.board).grid.flatten().filterNotNull().first { it.label == label }

internal fun BoardViewModel.touch(vararg labels: String) = labels.forEach { onCellClick(shownCell(it)) }

internal fun BoardViewModel.line(): List<String> = uiState.value.message.map { it.text }

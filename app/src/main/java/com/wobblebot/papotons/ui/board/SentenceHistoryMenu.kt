package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R
import com.wobblebot.papotons.grammar.sentenceText
import kotlinx.collections.immutable.ImmutableList

private val HISTORY_PICTURE_SIZE = 32.dp
private val HISTORY_WORD_SPACING = 8.dp
private val HISTORY_EMPTY_PADDING = 16.dp
private val HISTORY_EMPTY_MIN_HEIGHT = 48.dp

/**
 * The sentences already said, newest first, under the top bar. Touching one puts it back in the line;
 * its cross removes it. The keyboard and switch focus lands on the first sentence (or on the empty
 * notice), and after a removal on the sentence that took its place, never back at the top of the screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SentenceHistoryMenu(
    sentences: ImmutableList<SaidSentence>,
    onChosen: (Long) -> Unit,
    onRemoved: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequesters = remember { HashMap<Long, FocusRequester>() }
    val emptyNotice = remember { FocusRequester() }
    // The sentence that takes the focus once the removed one is gone; `null`: none pending.
    var focusAfterRemoval by remember { mutableStateOf<FocusTarget?>(null) }
    LaunchedEffect(sentences) {
        val target = focusAfterRemoval ?: return@LaunchedEffect
        when (target) {
            is FocusTarget.Sentence -> focusRequesters[target.id]?.takeIf { sentences.any { it.id == target.id } }?.requestFocus()
            FocusTarget.EmptyNotice -> if (sentences.isEmpty()) emptyNotice.requestFocus()
        }
        focusAfterRemoval = null
    }
    BarMenu(title = stringResource(R.string.sentence_history), modifier = modifier, traversalIndex = 0f) { firstEntry ->
        if (sentences.isEmpty()) {
            Text(
                text = stringResource(R.string.sentence_history_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .heightIn(min = HISTORY_EMPTY_MIN_HEIGHT)
                    .padding(horizontal = HISTORY_EMPTY_PADDING)
                    .focusRequester(firstEntry)
                    .focusRequester(emptyNotice)
                    .focusable(),
            )
        }
        sentences.forEachIndexed { index, sentence ->
            val requester = focusRequesters.getOrPut(sentence.id) { FocusRequester() }
            val text = sentenceText(sentence.words)
            BarMenuEntry(
                onClick = { onChosen(sentence.id) },
                modifier = Modifier.focusRequester(requester).then(if (index == 0) Modifier.focusRequester(firstEntry) else Modifier),
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = text },
                    horizontalArrangement = Arrangement.spacedBy(HISTORY_WORD_SPACING),
                    verticalArrangement = Arrangement.Center,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    sentence.words.forEach { word ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            word.pictures.forEach { picture -> CellPicture(picture, Modifier.size(HISTORY_PICTURE_SIZE)) }
                            Text(text = word.text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                ChildIconButton(
                    painter = painterResource(R.drawable.ic_clear),
                    label = stringResource(R.string.sentence_history_remove, text),
                    onClick = {
                        focusAfterRemoval = sentences.getOrNull(index + 1)?.let { FocusTarget.Sentence(it.id) }
                            ?: sentences.getOrNull(index - 1)?.let { FocusTarget.Sentence(it.id) }
                            ?: FocusTarget.EmptyNotice
                        onRemoved(sentence.id)
                    },
                )
            }
        }
    }
}

private sealed interface FocusTarget {
    data class Sentence(val id: Long) : FocusTarget

    data object EmptyNotice : FocusTarget
}

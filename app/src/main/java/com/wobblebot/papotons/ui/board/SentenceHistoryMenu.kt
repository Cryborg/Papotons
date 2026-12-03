package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.wobblebot.papotons.data.history.MAX_HISTORY_SENTENCES
import com.wobblebot.papotons.grammar.sentenceText
import com.wobblebot.papotons.ui.theme.LightCellColors
import kotlinx.collections.immutable.ImmutableList

private val HISTORY_PICTURE_SIZE = 32.dp
private val HISTORY_WORD_SPACING = 8.dp

/**
 * The sentences already said, newest first, under the top bar. Touching one puts it back in the line;
 * its cross, a target of its own beside it, removes it. The keyboard and switch focus lands on the first
 * sentence (or on the empty notice), and after a removal on the sentence that took its place, else on the
 * one before, never back at the top of the screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SentenceHistoryMenu(
    sentences: ImmutableList<SaidSentence>,
    onChosen: (Long) -> Unit,
    onRemoved: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // One per place in the list: after a removal the focus goes to a place, whichever sentence holds it.
    val focusRequesters = remember { List(MAX_HISTORY_SENTENCES) { FocusRequester() } }
    var removedIndex by remember { mutableStateOf<Int?>(null) }
    // The sentences hold pictograms: light, like the cells and the sentence line.
    LightCellColors {
        BarMenu(title = stringResource(R.string.sentence_history), modifier = modifier, traversalIndex = READ_IN_PLACE) { firstEntry ->
            LaunchedEffect(sentences) {
                val index = removedIndex ?: return@LaunchedEffect
                removedIndex = null
                val place = if (index < sentences.size) index else index - 1
                (focusRequesters.getOrNull(place) ?: firstEntry).requestFocus()
            }
            if (sentences.isEmpty()) {
                Text(
                    text = stringResource(R.string.sentence_history_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .heightIn(min = MENU_ENTRY_MIN_HEIGHT)
                        .padding(horizontal = MENU_ENTRY_PADDING)
                        .focusRequester(firstEntry)
                        .focusable(),
                )
            }
            sentences.forEachIndexed { index, sentence ->
                val text = sentenceText(sentence.words)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = MENU_ENTRY_PADDING),
                    horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BarMenuEntry(
                        onClick = { onChosen(sentence.id) },
                        modifier = Modifier
                            .weight(1f)
                            .then(focusRequesters.getOrNull(index)?.let { Modifier.focusRequester(it) } ?: Modifier)
                            .then(if (index == 0) Modifier.focusRequester(firstEntry) else Modifier),
                    ) {
                        FlowRow(
                            modifier = Modifier.clearAndSetSemantics { contentDescription = text },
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
                    }
                    IconButton(
                        onClick = {
                            removedIndex = index
                            onRemoved(sentence.id)
                        },
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_clear),
                            contentDescription = stringResource(R.string.sentence_history_remove, text),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

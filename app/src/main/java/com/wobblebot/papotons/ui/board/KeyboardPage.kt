package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.ACCENT_VARIANTS
import com.wobblebot.papotons.domain.APOSTROPHE_KEY
import com.wobblebot.papotons.domain.DIGIT_KEYS
import com.wobblebot.papotons.domain.HYPHEN_KEY
import com.wobblebot.papotons.domain.KEYBOARD_COLUMN_COUNT
import com.wobblebot.papotons.domain.KeyboardInput
import com.wobblebot.papotons.domain.KeyboardLayout
import com.wobblebot.papotons.ui.theme.LightCellColors

const val KEYBOARD_TEST_TAG = "keyboard"

private const val SWITCH_KEY_SPAN = 2f
private const val SPACE_KEY_SPAN = 4f
private const val DELETE_KEY_SPAN = 2f
private const val VALIDATE_KEY_SPAN = 2f
private const val DISABLED_KEY_ALPHA = 0.38f
private val WORD_HORIZONTAL_PADDING = 12.dp

// A line is about 1.2 times its font size; the rest is room for accents and descenders.
private const val WORD_ROW_HEIGHT_PER_FONT_SIZE = 1.4f

/** Spoken names of the keys whose character the voice reads badly or like another one. */
internal val KEY_NAMES: Map<Char, Int> = mapOf(
    APOSTROPHE_KEY to R.string.keyboard_apostrophe,
    HYPHEN_KEY to R.string.keyboard_hyphen,
    'à' to R.string.keyboard_a_grave,
    'â' to R.string.keyboard_a_circumflex,
    'æ' to R.string.keyboard_ae_ligature,
    'ç' to R.string.keyboard_c_cedilla,
    'é' to R.string.keyboard_e_acute,
    'è' to R.string.keyboard_e_grave,
    'ê' to R.string.keyboard_e_circumflex,
    'ë' to R.string.keyboard_e_diaeresis,
    'î' to R.string.keyboard_i_circumflex,
    'ï' to R.string.keyboard_i_diaeresis,
    'ô' to R.string.keyboard_o_circumflex,
    'œ' to R.string.keyboard_oe_ligature,
    'ù' to R.string.keyboard_u_grave,
    'û' to R.string.keyboard_u_circumflex,
    'ü' to R.string.keyboard_u_diaeresis,
    'ÿ' to R.string.keyboard_y_diaeresis,
)

/**
 * The child's keyboard, in place of the grid: the word being typed, the digits (or the variants of
 * a long-pressed letter), three rows of letters, then switch, space, delete and validate. Every row
 * has the same height and spans [KEYBOARD_COLUMN_COUNT] columns, left to right like the grid.
 */
@Composable
fun KeyboardPage(
    input: KeyboardInput,
    layout: KeyboardLayout,
    onInput: (change: (KeyboardInput) -> KeyboardInput) -> Unit,
    onSwitchLayout: () -> Unit,
    onWord: (closesKeyboard: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasWord = input.word != null
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = modifier.padding(GRID_PADDING), verticalArrangement = Arrangement.spacedBy(CELL_SPACING)) {
            WordInProgress(input.text)
            // The keys stay light, like the cells; the word in progress sits on the page.
            LightCellColors {
                val variants = input.variants
                if (variants == null) {
                    KeyRow(DIGIT_KEYS, input.variantsOf, onKey = { key -> onInput { it.type(key) } }, onLongKey = { key -> onInput { it.longPress(key) } })
                } else {
                    VariantsRow(variants, onChoose = { variant -> onInput { it.chooseVariant(variant) } }, onClose = { onInput(KeyboardInput::closeVariants) })
                }
                for (row in layout.letterRows) {
                    KeyRow(row, input.variantsOf, onKey = { key -> onInput { it.type(key) } }, onLongKey = { key -> onInput { it.longPress(key) } })
                }
                KeyboardRow {
                    val switchLabel = stringResource(if (layout == KeyboardLayout.AZERTY) R.string.keyboard_switch_to_alphabetical else R.string.keyboard_switch_to_azerty)
                    val switchDescription = stringResource(
                        if (layout == KeyboardLayout.AZERTY) R.string.keyboard_switch_to_alphabetical_description else R.string.keyboard_switch_to_azerty_description,
                    )
                    TextKey(switchLabel, switchDescription, SWITCH_KEY_SPAN, onClick = {
                        onInput(KeyboardInput::closeVariants)
                        onSwitchLayout()
                    })
                    TextKey(stringResource(R.string.keyboard_space), stringResource(R.string.keyboard_space_description), SPACE_KEY_SPAN, enabled = hasWord, onClick = {
                        onWord(false)
                    })
                    IconKey(painterResource(R.drawable.ic_backspace), stringResource(R.string.keyboard_delete_letter), DELETE_KEY_SPAN, enabled = input.text.isNotEmpty()) {
                        onInput(KeyboardInput::deleteLast)
                    }
                    IconKey(painterResource(R.drawable.ic_check), stringResource(R.string.keyboard_validate), VALIDATE_KEY_SPAN, enabled = hasWord) {
                        onWord(true)
                    }
                }
            }
        }
    }
}

/** Every row of the page has the same height. */
@Composable
private fun ColumnScope.KeyboardRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(CELL_SPACING),
        content = content,
    )
}

/** Text only, not a target. The end stays visible: the last letter typed is the one to check. */
@Composable
private fun ColumnScope.WordInProgress(text: String) {
    val description = if (text.isEmpty()) stringResource(R.string.keyboard_word_empty) else stringResource(R.string.keyboard_word_description, text)
    BoxWithConstraints(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = WORD_HORIZONTAL_PADDING)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val style = MaterialTheme.typography.headlineMedium
        // Not the auto size of the cells: with an ellipsis it only sees a word too wide, never too high.
        val fittingSize = with(LocalDensity.current) { (maxHeight / WORD_ROW_HEIGHT_PER_FONT_SIZE).toSp() }
        Text(
            text = text,
            style = style.copy(lineHeight = TextUnit.Unspecified),
            fontSize = if (fittingSize < style.fontSize) fittingSize else style.fontSize,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.StartEllipsis,
        )
    }
}

/** A row of characters, a shorter one centred: each key sits in the same column whatever the layout. */
@Composable
private fun ColumnScope.KeyRow(keys: List<Char>, variantsOf: Char?, onKey: (Char) -> Unit, onLongKey: (Char) -> Unit) {
    val sideGap = (KEYBOARD_COLUMN_COUNT - keys.size) / 2f
    KeyboardRow {
        if (sideGap > 0) Spacer(modifier = Modifier.weight(sideGap))
        for (key in keys) {
            CharacterKey(
                key,
                onClick = { onKey(key) },
                onLongClick = if (key in ACCENT_VARIANTS) ({ onLongKey(key) }) else null,
                areVariantsShown = key == variantsOf,
            )
        }
        if (sideGap > 0) Spacer(modifier = Modifier.weight(sideGap))
    }
}

/** In place of the digits: the letter, its variants, and a key that brings the digits back. */
@Composable
private fun ColumnScope.VariantsRow(variants: List<Char>, onChoose: (Char) -> Unit, onClose: () -> Unit) {
    KeyboardRow {
        for (variant in variants) {
            CharacterKey(variant, onClick = { onChoose(variant) })
        }
        val gap = KEYBOARD_COLUMN_COUNT - variants.size - 1
        if (gap > 0) Spacer(modifier = Modifier.weight(gap.toFloat()))
        IconKey(painterResource(R.drawable.ic_clear), stringResource(R.string.keyboard_close_accents), span = 1f, onClick = onClose)
    }
}

/**
 * Only a letter with variants has a long press: any other action would make a switch user pick from
 * a menu at every key. A press held on another key still types it.
 */
@Composable
private fun RowScope.CharacterKey(key: Char, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, areVariantsShown: Boolean = false) {
    Key(
        description = KEY_NAMES[key]?.let { stringResource(it) } ?: key.toString(),
        span = 1f,
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = if (onLongClick != null) stringResource(R.string.keyboard_accents_action) else null,
        // Said on the letter that keeps the focus: the variants row appearing elsewhere is not.
        state = if (areVariantsShown) stringResource(R.string.keyboard_accents_shown) else null,
    ) {
        CellLabel(key.toString(), LABEL_MAX_FONT_SIZE, Modifier.fillMaxSize())
    }
}

@Composable
private fun RowScope.TextKey(label: String, description: String, span: Float, enabled: Boolean = true, onClick: () -> Unit) {
    Key(description = description, span = span, enabled = enabled, onClick = onClick) {
        CellLabel(label, LABEL_MAX_FONT_SIZE, Modifier.fillMaxSize())
    }
}

@Composable
private fun RowScope.IconKey(painter: Painter, description: String, span: Float, enabled: Boolean = true, onClick: () -> Unit) {
    Key(description = description, span = span, enabled = enabled, onClick = onClick) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(painter, contentDescription = null)
        }
    }
}

/** A key: a card with a visible outline, the whole card is the target, like a cell. */
@Composable
private fun RowScope.Key(
    description: String,
    span: Float,
    onClick: () -> Unit,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    state: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier
            .weight(span)
            .fillMaxHeight()
            // Like the cells: a key smaller than 48 dp still gets the finger.
            .minimumInteractiveComponentSize()
            .clip(BoardCardShape)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel,
                role = Role.Button,
            )
            // Clears only the label drawn inside: the click, long click and role above stay.
            .clearAndSetSemantics {
                contentDescription = description
                if (state != null) stateDescription = state
            }
            // Disabled, the outline fades with the label: the state shows at a glance.
            .alpha(if (enabled) 1f else DISABLED_KEY_ALPHA),
        shape = BoardCardShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(BOARD_CARD_BORDER_WIDTH, MaterialTheme.colorScheme.outline),
        content = content,
    )
}

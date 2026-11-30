package com.wobblebot.papotons.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.PreferencesReset

private val CARD_PADDING = 16.dp
private val CARD_SPACING = 8.dp

/** Top of the Settings home until [onAcknowledge]; nothing for [PreferencesReset.None]. */
@Composable
fun PreferencesResetCard(reset: PreferencesReset, onAcknowledge: (PreferencesReset) -> Unit) {
    // Red only for lost caregivers, which weaken the adult gate; the other file at worst changes the open user.
    val (body, colors) = when (reset) {
        PreferencesReset.None -> return
        PreferencesReset.Settings ->
            R.string.preferences_reset_settings to BadgeColors(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        PreferencesReset.Caregivers ->
            R.string.preferences_reset_caregivers to BadgeColors(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
    }
    // A new notice is a new node: TalkBack does not stay on the previous notice's button.
    key(reset) {
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.container, contentColor = colors.content),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(CARD_PADDING), verticalArrangement = Arrangement.spacedBy(CARD_SPACING)) {
                Text(
                    text = stringResource(R.string.preferences_reset_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { onAcknowledge(reset) }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.preferences_reset_acknowledge), color = colors.content)
                }
            }
        }
    }
}

@Preview
@Composable
private fun PreferencesResetCardPreview() {
    PreferencesResetCard(PreferencesReset.Caregivers, onAcknowledge = {})
}

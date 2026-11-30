package com.wobblebot.papotons.ui.edit

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.wobblebot.papotons.R

private val QUESTION_SPACING = 12.dp

/**
 * Le contrôle parental avant une zone réservée aux adultes (édition, acquittement d'une perte).
 * Une bonne réponse appelle [onPassed] ; une mauvaise referme le contrôle par [onClose] : pas
 * d'essais en rafale. La question n'est pas gardée à la rotation (`remember`) : une nouvelle
 * question, c'est sans gêne pour un adulte.
 */
@Composable
fun ParentalGateDialog(onPassed: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val wrongAnswer = stringResource(R.string.parental_gate_wrong)
    val question = remember { ParentalQuestion.random() }
    var answer by remember { mutableStateOf("") }
    val canSubmit = answer.isNotBlank()
    val submit = {
        // An empty answer (Enter pressed too early) must not close the gate, as in CaregiverGateDialog.
        if (canSubmit) {
            if (question.isAnsweredBy(answer)) {
                onPassed()
            } else {
                // Long: TalkBack reads toasts, and the dialog closes at the same time, so a slow
                // reading must not miss why.
                Toast.makeText(context, wrongAnswer, Toast.LENGTH_LONG).show()
                onClose()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        // Un tap à côté ne ferme jamais une modale : seuls ses boutons et le retour arrière.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.parental_gate_title)) },
        text = {
            // Grande police et clavier ouvert : sans défilement, le champ de réponse sortirait de la fenêtre.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.parental_gate_question, question.first, question.second))
                Spacer(modifier = Modifier.height(QUESTION_SPACING))
                CodeField(
                    value = answer,
                    onValueChange = { answer = it },
                    label = stringResource(R.string.parental_gate_answer),
                    onDone = submit,
                    requestsFocus = true,
                    maxLength = null,
                    isSecret = false,
                )
            }
        },
        confirmButton = {
            Button(onClick = submit, enabled = canSubmit) {
                Text(stringResource(R.string.parental_gate_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) {
                Text(stringResource(R.string.parental_gate_cancel))
            }
        },
    )
}

@Preview
@Composable
private fun ParentalGateDialogPreview() {
    ParentalGateDialog(onPassed = {}, onClose = {})
}

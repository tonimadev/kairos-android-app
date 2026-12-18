package digital.tonima.kairos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import digital.tonima.core.viewmodel.AlarmUiState
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.ChecklistItem

@Composable
fun AlarmChallengeCard(
    uiState: AlarmUiState,
    onMathInputChanged: (String) -> Unit,
    onSubmitMath: () -> Unit,
    onCodeInputChanged: (String) -> Unit,
    onSubmitCode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.challengeType == AlarmChallengeType.NONE || uiState.challengeSolved) return

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (uiState.challengeType) {
                AlarmChallengeType.MATH -> {
                    Text(
                        text = stringResource(R.string.challenge_math_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = uiState.mathQuestion,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = uiState.mathInput,
                        onValueChange = onMathInputChanged,
                        isError = uiState.mathError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (uiState.mathError) {
                        Text(
                            text = stringResource(R.string.challenge_incorrect_answer),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(onClick = onSubmitMath, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.challenge_verify_and_stop))
                    }
                }
                AlarmChallengeType.SHAKE -> {
                    Text(
                        text = stringResource(R.string.challenge_shake_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val progress =
                        if (uiState.shakesRequired > 0) {
                            uiState.shakesCompleted.toFloat() / uiState.shakesRequired.toFloat()
                        } else {
                            0f
                        }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.challenge_shake_progress,
                                uiState.shakesCompleted,
                                uiState.shakesRequired,
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                AlarmChallengeType.QR_OR_NFC -> {
                    Text(
                        text = stringResource(R.string.challenge_nfc_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.challenge_nfc_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = uiState.codeInput,
                        onValueChange = onCodeInputChanged,
                        isError = uiState.codeError,
                        singleLine = true,
                        label = { Text(stringResource(R.string.challenge_code_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (uiState.codeError) {
                        Text(
                            text = stringResource(R.string.challenge_incorrect_answer),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(
                        onClick = { onSubmitCode(uiState.codeInput) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.challenge_verify_and_stop))
                    }
                }
                AlarmChallengeType.NONE -> Unit
            }
        }
    }
}

@Composable
fun AlarmChecklistCard(
    items: List<ChecklistItem>,
    onToggleItem: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.alarm_checklist_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = item.isChecked,
                        onCheckedChange = { onToggleItem(item.id, it) },
                    )
                    Text(
                        text = item.text,
                        style =
                            MaterialTheme.typography.bodyMedium.copy(
                                textDecoration =
                                    if (item.isChecked) {
                                        TextDecoration.LineThrough
                                    } else {
                                        TextDecoration.None
                                    },
                            ),
                    )
                }
            }
        }
    }
}

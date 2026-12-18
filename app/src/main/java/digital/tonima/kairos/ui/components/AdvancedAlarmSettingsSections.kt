package digital.tonima.kairos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import digital.tonima.core.viewmodel.SettingsUiState
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.model.AlarmRule
import digital.tonima.kairos.core.model.AlarmRuleAction
import digital.tonima.kairos.core.model.ChallengeDifficulty
import digital.tonima.kairos.core.model.isAlarmPausedAt
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

@Composable
fun AdvancedAlarmSettingsSections(
    settingsUiState: SettingsUiState,
    settingsActions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        VacationPauseSection(
            pauseUntilEpochMillis = settingsUiState.pauseUntilEpochMillis,
            onPauseUntilChanged = settingsActions.onPauseUntilChanged,
        )
        CascadingPreAlertsSection(
            selectedOffsets = settingsUiState.cascadeOffsetsMinutes,
            onOffsetsChanged = settingsActions.onCascadeOffsetsChanged,
        )
        SmartAlarmRulesSection(
            rules = settingsUiState.alarmRules,
            onAddRule = settingsActions.onAddAlarmRule,
            onToggleRule = settingsActions.onToggleAlarmRule,
            onDeleteRule = settingsActions.onDeleteAlarmRule,
        )
        AntiSnoozeChallengeSection(
            challengeType = settingsUiState.alarmChallengeType,
            difficulty = settingsUiState.challengeDifficulty,
            targetCode = settingsUiState.challengeTargetCode.orEmpty(),
            onTypeChanged = settingsActions.onChallengeTypeChanged,
            onDifficultyChanged = settingsActions.onChallengeDifficultyChanged,
            onTargetCodeChanged = settingsActions.onChallengeTargetCodeChanged,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VacationPauseSection(
    pauseUntilEpochMillis: Long?,
    onPauseUntilChanged: (Long?) -> Unit,
) {
    val now = System.currentTimeMillis()
    val isPaused = isAlarmPausedAt(pauseUntilEpochMillis, now)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.vacation_pause_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (isPaused && pauseUntilEpochMillis != null) {
                val formatted =
                    Instant.ofEpochMilli(pauseUntilEpochMillis)
                        .atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                Text(
                    text = stringResource(R.string.vacation_pause_active_until, formatted),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Button(onClick = { onPauseUntilChanged(null) }) {
                    Text(stringResource(R.string.vacation_pause_resume))
                }
            } else {
                Text(
                    text = stringResource(R.string.vacation_pause_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val tomorrow8Am =
                                LocalDate.now().plusDays(1)
                                    .atTime(LocalTime.of(8, 0))
                                    .atZone(ZoneId.systemDefault())
                                    .toInstant()
                                    .toEpochMilli()
                            onPauseUntilChanged(tomorrow8Am)
                        },
                    ) {
                        Text(stringResource(R.string.vacation_pause_tomorrow))
                    }
                    OutlinedButton(onClick = { onPauseUntilChanged(now + THREE_DAYS_MS) }) {
                        Text(stringResource(R.string.vacation_pause_3_days))
                    }
                    OutlinedButton(onClick = { onPauseUntilChanged(now + SEVEN_DAYS_MS) }) {
                        Text(stringResource(R.string.vacation_pause_7_days))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CascadingPreAlertsSection(
    selectedOffsets: List<Long>,
    onOffsetsChanged: (List<Long>) -> Unit,
) {
    val options = listOf(60L, 30L, 15L, 5L)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.cascade_pre_alerts_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.cascade_pre_alerts_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { minutes ->
                    val selected = minutes in selectedOffsets
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val next =
                                if (selected) {
                                    selectedOffsets - minutes
                                } else {
                                    (selectedOffsets + minutes).distinct().sortedDescending()
                                }
                            onOffsetsChanged(next)
                        },
                        label = { Text(stringResource(R.string.cascade_minutes_before, minutes.toInt())) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartAlarmRulesSection(
    rules: List<AlarmRule>,
    onAddRule: (AlarmRule) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onDeleteRule: (String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.smart_rules_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                IconButton(onClick = { showAddDialog = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.smart_rules_add),
                    )
                }
            }
            if (rules.isEmpty()) {
                Text(
                    text = stringResource(R.string.smart_rules_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                rules.forEachIndexed { index, rule ->
                    if (index > 0) HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.name, fontWeight = FontWeight.Medium)
                            val subtitle =
                                listOfNotNull(
                                    rule.titleContains?.takeIf { it.isNotBlank() },
                                    rule.action.name,
                                ).joinToString(" • ")
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { onToggleRule(rule.id, it) },
                        )
                        IconButton(onClick = { onDeleteRule(rule.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.smart_rules_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddAlarmRuleDialog(
            onDismiss = { showAddDialog = false },
            onSave = { rule ->
                onAddRule(rule)
                showAddDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAlarmRuleDialog(
    onDismiss: () -> Unit,
    onSave: (AlarmRule) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var keyword by remember { mutableStateOf("") }
    var selectedAction by remember { mutableStateOf(AlarmRuleAction.SKIP_ALARM) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.smart_rules_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.smart_rules_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    label = { Text(stringResource(R.string.smart_rules_keyword_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AlarmRuleAction.SKIP_ALARM to R.string.smart_rules_action_skip,
                        AlarmRuleAction.VIBRATE_ONLY to R.string.smart_rules_action_vibrate,
                        AlarmRuleAction.FORCE_RING to R.string.smart_rules_action_ring,
                    ).forEach { (action, labelRes) ->
                        FilterChip(
                            selected = selectedAction == action,
                            onClick = { selectedAction = action },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && keyword.isNotBlank(),
                onClick = {
                    onSave(
                        AlarmRule(
                            id = UUID.randomUUID().toString(),
                            name = name.trim(),
                            titleContains = keyword.trim(),
                            action = selectedAction,
                        ),
                    )
                },
            ) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AntiSnoozeChallengeSection(
    challengeType: AlarmChallengeType,
    difficulty: ChallengeDifficulty,
    targetCode: String,
    onTypeChanged: (AlarmChallengeType) -> Unit,
    onDifficultyChanged: (ChallengeDifficulty) -> Unit,
    onTargetCodeChanged: (String?) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.anti_snooze_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AlarmChallengeType.NONE to R.string.challenge_type_none,
                    AlarmChallengeType.MATH to R.string.challenge_type_math,
                    AlarmChallengeType.SHAKE to R.string.challenge_type_shake,
                    AlarmChallengeType.QR_OR_NFC to R.string.challenge_type_nfc_code,
                ).forEach { (type, labelRes) ->
                    FilterChip(
                        selected = challengeType == type,
                        onClick = { onTypeChanged(type) },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }
            if (challengeType == AlarmChallengeType.MATH || challengeType == AlarmChallengeType.SHAKE) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ChallengeDifficulty.EASY to R.string.challenge_difficulty_easy,
                        ChallengeDifficulty.MEDIUM to R.string.challenge_difficulty_medium,
                        ChallengeDifficulty.HARD to R.string.challenge_difficulty_hard,
                    ).forEach { (diff, labelRes) ->
                        FilterChip(
                            selected = difficulty == diff,
                            onClick = { onDifficultyChanged(diff) },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
            }
            if (challengeType == AlarmChallengeType.QR_OR_NFC) {
                var codeText by remember(targetCode) { mutableStateOf(targetCode) }
                OutlinedTextField(
                    value = codeText,
                    onValueChange = {
                        codeText = it
                        onTargetCodeChanged(it)
                    },
                    label = { Text(stringResource(R.string.challenge_target_code_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private const val THREE_DAYS_MS = 3L * 24 * 60 * 60 * 1000L
private const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000L

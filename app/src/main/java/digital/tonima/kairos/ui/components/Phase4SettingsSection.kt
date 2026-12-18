package digital.tonima.kairos.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import digital.tonima.core.viewmodel.SettingsUiState
import digital.tonima.kairos.core.R

@Composable
fun Phase4SettingsSection(
    settingsUiState: SettingsUiState,
    settingsActions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val exportLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri != null) {
                settingsActions.onExportBackup(uri.toString())
            }
        }
    val importLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                settingsActions.onImportBackup(uri.toString())
            }
        }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.phase4_automation_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Phase4SwitchRow(
                    title = stringResource(R.string.live_countdown_setting_title),
                    checked = settingsUiState.isLiveCountdownEnabled,
                    onCheckedChange = settingsActions.onLiveCountdownToggle,
                )
                Phase4SwitchRow(
                    title = stringResource(R.string.meeting_end_guard_setting_title),
                    checked = settingsUiState.isMeetingEndGuardEnabled,
                    onCheckedChange = settingsActions.onMeetingEndGuardToggle,
                )
                Phase4SwitchRow(
                    title = stringResource(R.string.wear_wrist_only_setting_title),
                    checked = settingsUiState.isWearWristOnlyAlarmEnabled,
                    onCheckedChange = settingsActions.onWearWristOnlyToggle,
                )
                Phase4SwitchRow(
                    title = stringResource(R.string.automation_intents_setting_title),
                    checked = settingsUiState.isAutomationIntentsEnabled,
                    onCheckedChange = settingsActions.onAutomationIntentsToggle,
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.backup_restore_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.backup_restore_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { exportLauncher.launch("kairos-backup.json") },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.backup_export_button))
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(stringResource(R.string.backup_import_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun Phase4SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

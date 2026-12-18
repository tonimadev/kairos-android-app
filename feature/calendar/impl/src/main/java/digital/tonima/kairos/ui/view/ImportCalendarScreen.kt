package digital.tonima.kairos.ui.view

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons.AutoMirrored.Filled
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import digital.tonima.core.viewmodel.ImportCalendarIntent
import digital.tonima.core.viewmodel.ImportCalendarViewModel
import digital.tonima.kairos.core.R
import digital.tonima.kairos.ui.components.IcsSubscriptionsSection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportCalendarScreen(
    viewModel: ImportCalendarViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    val presetColors =
        listOf(
            Color(0xFFF44336),
            Color(0xFFE91E63),
            Color(0xFF9C27B0),
            Color(0xFF673AB7),
            Color(0xFF3F51B5),
            Color(0xFF2196F3),
            Color(0xFF03A9F4),
            Color(0xFF00BCD4),
            Color(0xFF009688),
            Color(0xFF4CAF50),
            Color(0xFF8BC34A),
            Color(0xFFCDDC39),
            Color(0xFFFFEB3B),
            Color(0xFFFFC107),
            Color(0xFFFF9800),
            Color(0xFFFF5722),
        )

    val filePickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent(),
        ) { uri ->
            if (uri != null) {
                viewModel.handleIntent(ImportCalendarIntent.FileSelected(uri.toString()))
            }
        }

    if (state.isSuccess) {
        AlertDialog(
            onDismissRequest = {
                viewModel.handleIntent(ImportCalendarIntent.ResetSuccess)
                onNavigateBack()
            },
            title = { Text(stringResource(R.string.import_calendar_success_title)) },
            text = { Text(stringResource(R.string.import_calendar_success_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.handleIntent(ImportCalendarIntent.ResetSuccess)
                    onNavigateBack()
                }) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }

    state.error?.let { error ->
        AlertDialog(
            onDismissRequest = { viewModel.handleIntent(ImportCalendarIntent.DismissError) },
            title = { Text(stringResource(R.string.import_calendar_error_title)) },
            text = { Text(error.asString(LocalContext.current)) },
            confirmButton = {
                TextButton(onClick = { viewModel.handleIntent(ImportCalendarIntent.DismissError) }) {
                    Text(stringResource(R.string.ok))
                }
            },
        )
    }

    androidx.activity.compose.BackHandler(onBack = onNavigateBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.import_calendar)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.calendarName,
                onValueChange = { viewModel.handleIntent(ImportCalendarIntent.UpdateName(it)) },
                label = { Text(stringResource(R.string.import_calendar_name_label)) },
                modifier = Modifier.fillMaxWidth(),
            )

            Text(stringResource(R.string.import_calendar_source_title), style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = state.url,
                onValueChange = { viewModel.handleIntent(ImportCalendarIntent.UpdateUrl(it)) },
                label = { Text(stringResource(R.string.import_calendar_url_label)) },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.fileUri == null,
            )

            Text(stringResource(R.string.import_calendar_or), modifier = Modifier.align(Alignment.CenterHorizontally))

            Button(
                onClick = { filePickerLauncher.launch("*/*") },
                modifier = Modifier.fillMaxWidth(),
                colors =
                    if (state.fileUri != null) {
                        ButtonDefaults.filledTonalButtonColors()
                    } else {
                        ButtonDefaults.buttonColors()
                    },
            ) {
                Text(
                    stringResource(
                        if (state.fileUri != null) {
                            R.string.import_calendar_file_selected
                        } else {
                            R.string.import_calendar_select_file
                        },
                    ),
                )
            }

            Text(stringResource(R.string.import_calendar_color_title), style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(presetColors) { color ->
                    val isSelected = state.calendarColor == color.toArgb()
                    Box(
                        modifier =
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { viewModel.handleIntent(ImportCalendarIntent.UpdateColor(color.toArgb())) }
                                .border(
                                    width = if (isSelected) 3.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                ),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.import_calendar_enable_alarms))
                Switch(
                    checked = state.alarmsEnabled,
                    onCheckedChange = { viewModel.handleIntent(ImportCalendarIntent.ToggleAlarms(it)) },
                )
            }

            if (state.url.isNotBlank() && state.fileUri == null) {
                Text(
                    text = stringResource(R.string.ics_sync_interval_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(6, 12, 24).forEach { hours ->
                        FilterChip(
                            selected = state.syncIntervalHours == hours,
                            onClick = { viewModel.handleIntent(ImportCalendarIntent.UpdateSyncInterval(hours)) },
                            label = { Text(stringResource(R.string.ics_sync_interval_hours, hours)) },
                        )
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.handleIntent(ImportCalendarIntent.SubscribeUrl) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isLoading,
                ) {
                    Text(stringResource(R.string.ics_subscribe_and_sync))
                }
            }

            Button(
                onClick = { viewModel.handleIntent(ImportCalendarIntent.SubmitImport) },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading,
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                } else {
                    Text(stringResource(R.string.import_calendar_submit))
                }
            }

            IcsSubscriptionsSection(
                subscriptions = state.subscriptions,
                syncingSubscriptionId = state.syncingSubscriptionId,
                onSyncNow = { viewModel.handleIntent(ImportCalendarIntent.SyncSubscriptionNow(it)) },
                onRemove = { viewModel.handleIntent(ImportCalendarIntent.RemoveSubscription(it)) },
            )
        }
    }
}

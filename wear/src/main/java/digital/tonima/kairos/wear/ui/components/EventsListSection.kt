package digital.tonima.kairos.wear.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import digital.tonima.core.viewmodel.uimodel.EventUiModel
import digital.tonima.kairos.core.R as coreR

/**
 * Adds one list item per event. Each card must be its own item: composing several cards inside a
 * single item stacks them at the same position, so only the last event would be visible.
 */
fun ScalingLazyListScope.eventsListItems(
    events: List<EventUiModel>,
    isRefreshing: Boolean,
    isGlobalAlarmEnabled: Boolean,
    onEventToggle: (event: EventUiModel, isEnabled: Boolean, applyToSeries: Boolean) -> Unit,
) {
    if (events.isEmpty()) {
        if (!isRefreshing) {
            item { Text(text = stringResource(coreR.string.no_events_found_for_this_day)) }
        }
        return
    }

    items(events.sortedBy { it.startTime }, key = { it.uniqueIntentId }) { event ->
        EventListRow(event, isGlobalAlarmEnabled, onEventToggle)
    }
}

@Composable
private fun EventListRow(
    event: EventUiModel,
    isGlobalAlarmEnabled: Boolean,
    onEventToggle: (event: EventUiModel, isEnabled: Boolean, applyToSeries: Boolean) -> Unit,
) {
    val pendingToggle = remember(event.id, event.startTime) { mutableStateOf<Pair<EventUiModel, Boolean>?>(null) }

    EventCard(
        event = event,
        isGloballyEnabled = isGlobalAlarmEnabled,
        onToggle = { isEnabled ->
            if (event.isRecurring) {
                pendingToggle.value = event to isEnabled
            } else {
                onEventToggle(event, isEnabled, false)
            }
        },
    )

    if (pendingToggle.value != null) {
        pendingToggle.value?.let { (pendingEvent, pendingEnabled) ->
            if (pendingEvent.id == event.id && pendingEvent.startTime == event.startTime) {
                Dialog(
                    visible = true,
                    onDismissRequest = { pendingToggle.value = null },
                ) {
                    val listState = rememberScalingLazyListState()

                    Scaffold(
                        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
                    ) {
                        ScalingLazyColumn(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                            state = listState,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            item {
                                Text(
                                    text = stringResource(coreR.string.update_alarm_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 24.dp),
                                )
                            }
                            item { Spacer(modifier = Modifier.height(8.dp)) }
                            item {
                                Text(
                                    text = stringResource(coreR.string.update_alarm_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 24.dp),
                                )
                            }
                            item { Spacer(modifier = Modifier.height(16.dp)) }

                            item {
                                Button(
                                    onClick = {
                                        onEventToggle(pendingEvent, pendingEnabled, true)
                                        pendingToggle.value = null
                                    },
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp),
                                ) {
                                    Text(
                                        text = stringResource(coreR.string.recurring_option),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }

                            item { Spacer(modifier = Modifier.height(8.dp)) }

                            item {
                                Button(
                                    onClick = {
                                        onEventToggle(pendingEvent, pendingEnabled, false)
                                        pendingToggle.value = null
                                    },
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                        ),
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp),
                                ) {
                                    Text(
                                        text = stringResource(coreR.string.only_this_option),
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

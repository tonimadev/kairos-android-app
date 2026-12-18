package digital.tonima.core.viewmodel

import androidx.compose.runtime.Immutable
import digital.tonima.kairos.core.model.IcsSubscription

@Immutable
data class ImportCalendarUiState(
    val url: String = "",
    val fileUri: String? = null,
    val calendarName: String = "",
    val calendarColor: Int = 0xFF2196F3.toInt(),
    val alarmsEnabled: Boolean = false,
    val syncIntervalHours: Int = IcsSubscription.DEFAULT_SYNC_INTERVAL_HOURS,
    val subscriptions: List<IcsSubscription> = emptyList(),
    val syncingSubscriptionId: String? = null,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val error: UiText? = null,
    val effect: ImportCalendarSideEffect? = null,
)

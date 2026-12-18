package digital.tonima.core.viewmodel

import digital.tonima.kairos.core.navigation.BaseIntent

sealed class ImportCalendarIntent : BaseIntent {
    data object ConsumeEffect : ImportCalendarIntent()

    data class UpdateUrl(val url: String) : ImportCalendarIntent()

    data class FileSelected(val uri: String) : ImportCalendarIntent()

    data class UpdateName(val name: String) : ImportCalendarIntent()

    data class UpdateColor(val color: Int) : ImportCalendarIntent()

    data class ToggleAlarms(val enabled: Boolean) : ImportCalendarIntent()

    data class UpdateSyncInterval(val hours: Int) : ImportCalendarIntent()

    object SubmitImport : ImportCalendarIntent()

    object SubscribeUrl : ImportCalendarIntent()

    data class SyncSubscriptionNow(val subscriptionId: String) : ImportCalendarIntent()

    data class RemoveSubscription(val subscriptionId: String) : ImportCalendarIntent()

    object DismissError : ImportCalendarIntent()

    object ResetSuccess : ImportCalendarIntent()
}

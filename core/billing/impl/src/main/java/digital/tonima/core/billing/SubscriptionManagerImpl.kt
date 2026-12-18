package digital.tonima.core.billing

import android.app.Activity
import com.paulrybitskyi.hiltbinder.BindType
import com.paulrybitskyi.hiltbinder.BindType.Component.SINGLETON
import digital.tonima.paywall.core.PayWallManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

/**
 * Thin adapter over the shared [PayWallManager], keeping the
 * [SubscriptionManager] contract the rest of the app already depends on. All
 * the native BillingClient handling (connection, queries, acknowledgment,
 * offer token resolution) now lives in the PayWall SDK instead of being
 * duplicated here.
 */
@Singleton
@BindType(installIn = SINGLETON, to = SubscriptionManager::class)
class SubscriptionManagerImpl
    @Inject
    constructor(
        private val payWallManager: PayWallManager,
    ) : SubscriptionManager {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var pendingLaunchJob: Job? = null

        private val _subscriptionErrors = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override val subscriptionErrors: Flow<Unit> = _subscriptionErrors.asSharedFlow()

        override val isReady: StateFlow<Boolean> = payWallManager.isReady

        override val isProUser: StateFlow<Boolean> =
            payWallManager.ownedProductIds
                .map { owned -> owned.contains(MONTHLY_SUBSCRIPTION_PLAN) }
                .stateIn(scope, SharingStarted.Eagerly, false)

        override fun connect() {
            payWallManager.connect()
        }

        override fun launchSubscriptionFlow(activity: Activity) {
            if (activity.isFinishing || activity.isDestroyed) return
            pendingLaunchJob?.cancel()
            if (payWallManager.isReady.value) {
                launchMonthlyPlan(activity)
                return
            }
            // Not ready yet (e.g. connection still in progress or was retried
            // in the background) - connect and retry once it comes up, instead
            // of silently dropping the tap.
            val activityRef = WeakReference(activity)
            payWallManager.connect()
            pendingLaunchJob =
                scope.launch {
                    val becameReady =
                        withTimeoutOrNull(READY_TIMEOUT_MS.milliseconds) {
                            payWallManager.isReady.first { it }
                            true
                        } ?: false
                    val currentActivity = activityRef.get()
                    if (becameReady && currentActivity != null &&
                        !currentActivity.isFinishing && !currentActivity.isDestroyed
                    ) {
                        launchMonthlyPlan(currentActivity)
                    } else if (!becameReady) {
                        _subscriptionErrors.tryEmit(Unit)
                    }
                }
        }

        private fun launchMonthlyPlan(activity: Activity) {
            payWallManager.launchSubscription(
                activity,
                MONTHLY_SUBSCRIPTION_PLAN,
                MONTHLY_SUBSCRIPTION_BASE_PLAN,
                MONTHLY_SUBSCRIPTION_TRIAL_OFFER,
            )
        }

        override fun refresh() {
            payWallManager.refresh()
        }

        private companion object {
            const val READY_TIMEOUT_MS = 15_000L
        }
    }

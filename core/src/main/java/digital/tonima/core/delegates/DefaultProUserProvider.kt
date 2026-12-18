package digital.tonima.core.delegates

import com.paulrybitskyi.hiltbinder.BindType
import com.paulrybitskyi.hiltbinder.BindType.Component.SINGLETON
import digital.tonima.core.analytics.CrashReporter
import digital.tonima.core.analytics.coroutineExceptionHandler
import digital.tonima.core.analytics.runOrReport
import digital.tonima.core.billing.BillingManager
import digital.tonima.core.billing.SubscriptionManager
import digital.tonima.core.repository.AppPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@BindType(installIn = SINGLETON, to = ProUserProvider::class)
class DefaultProUserProvider
    @Inject
    constructor(
        private val billingManager: BillingManager,
        private val subscriptionManager: SubscriptionManager,
        private val appPreferencesRepository: AppPreferencesRepository,
        private val crashReporter: CrashReporter,
    ) : ProUserProvider {
        private val scope =
            CoroutineScope(
                SupervisorJob() + Dispatchers.Main + crashReporter.coroutineExceptionHandler("DefaultProUserProvider"),
            )

        // Only the value shown until billing answers: an unreadable cache falls back to "not pro".
        private val initialProStatus =
            crashReporter.runOrReport("DefaultProUserProvider: failed to read cached pro status", fallback = false) {
                runBlocking { appPreferencesRepository.isProUser().first() }
            }

        private val initialAiStatus =
            crashReporter.runOrReport("DefaultProUserProvider: failed to read cached ai status", fallback = false) {
                runBlocking { appPreferencesRepository.isAiUser().first() }
            }

        override val isProUser: StateFlow<Boolean> =
            combine(
                billingManager.isProUser,
                billingManager.isReady,
                subscriptionManager.isProUser,
                subscriptionManager.isReady,
            ) { inApp, billingReady, sub, subReady ->
                when {
                    inApp || sub -> true
                    billingReady && subReady -> false
                    else -> initialProStatus
                }
            }.stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, initialProStatus)

        override val isAiUser: StateFlow<Boolean> =
            combine(
                subscriptionManager.isProUser,
                subscriptionManager.isReady,
            ) { sub, subReady ->
                when {
                    sub -> true
                    subReady -> false
                    else -> initialAiStatus
                }
            }.stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, initialAiStatus)

        init {
            billingManager.connect()
            subscriptionManager.connect()

            // Persist pro status only when positively granted or both stores have answered.
            combine(isProUser, billingManager.isReady, subscriptionManager.isReady) { isPro, billingReady, subReady ->
                Triple(isPro, billingReady, subReady)
            }.onEach { (isPro, billingReady, subReady) ->
                if (isPro || (billingReady && subReady)) {
                    appPreferencesRepository.setProUser(isPro)
                }
            }.launchIn(scope)

            // Persist AI status only when positively granted or subscription store has answered.
            combine(isAiUser, subscriptionManager.isReady) { isAi, subReady ->
                isAi to subReady
            }.onEach { (isAi, subReady) ->
                if (isAi || subReady) {
                    appPreferencesRepository.setAiUser(isAi)
                }
            }.launchIn(scope)
        }

        override fun refresh() {
            billingManager.refresh()
            subscriptionManager.refresh()
        }
    }

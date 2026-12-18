package digital.tonima.kairos

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dagger.hilt.android.AndroidEntryPoint
import digital.tonima.core.billing.BillingManager
import digital.tonima.core.billing.SubscriptionManager
import digital.tonima.core.inappupdate.InAppUpdateManager
import digital.tonima.kairos.core.ads.consent.AdsConsent
import digital.tonima.kairos.core.ui.theme.KairosTheme
import digital.tonima.kairos.inappupdate.InAppUpdateDelegate
import digital.tonima.kairos.ui.view.EventScreen
import digital.tonima.kairos.ui.widget.UpcomingEventWidgetRefresh
import kotlinx.coroutines.launch
import logcat.logcat
import javax.inject.Inject
import digital.tonima.kairos.core.R as CoreR

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var billingManager: BillingManager

    @Inject
    lateinit var subscriptionManager: SubscriptionManager

    @Inject
    lateinit var inAppUpdateManager: InAppUpdateManager
    private lateinit var inAppUpdateDelegate: InAppUpdateDelegate

    private val updateLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode != RESULT_OK) {
                logcat {
                    "App update flow failed or was canceled. Result code: ${result.resultCode}"
                }
                Toast.makeText(this, CoreR.string.update_fail_or_canceled, Toast.LENGTH_LONG).show()
            } else {
                logcat {
                    "App update flow completed successfully."
                }
            }
        }

    private var pendingShortcutAction by mutableStateOf<String?>(null)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        pendingShortcutAction = intent?.action
        billingManager.connect()
        subscriptionManager.connect()
        // Shows the consent form when required; ad requests stay blocked until it allows them.
        if (savedInstanceState == null) {
            AdsConsent.gather(this)
        }
        setContent {
            KairosTheme {
                val windowSizeClass = calculateWindowSizeClass(this)
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val scope = rememberCoroutineScope()
                    val rememberSnackbarHostState = remember { SnackbarHostState() }

                    inAppUpdateDelegate =
                        remember(rememberSnackbarHostState, scope, inAppUpdateManager, this) {
                            InAppUpdateDelegate(
                                activity = this,
                                inAppUpdateManager = inAppUpdateManager,
                                snackbarHostState = rememberSnackbarHostState,
                                coroutineScope = scope,
                                updateLauncher = updateLauncher,
                            )
                        }

                    LaunchedEffect(inAppUpdateDelegate) {
                        inAppUpdateDelegate.onCreate()
                    }

                    LaunchedEffect(billingManager, subscriptionManager) {
                        launch {
                            billingManager.purchaseErrors.collect {
                                rememberSnackbarHostState.showSnackbar(
                                    message = getString(CoreR.string.billing_store_unavailable),
                                )
                            }
                        }
                        launch {
                            subscriptionManager.subscriptionErrors.collect {
                                rememberSnackbarHostState.showSnackbar(
                                    message = getString(CoreR.string.billing_store_unavailable),
                                )
                            }
                        }
                    }

                    EventScreen(
                        snackbarHostState = rememberSnackbarHostState,
                        onPurchaseRequest = { billingManager.launchPurchaseFlow(this) },
                        onSubscriptionRequest = { subscriptionManager.launchSubscriptionFlow(this) },
                        windowSizeClass = windowSizeClass,
                        shortcutAction = pendingShortcutAction,
                        onShortcutHandled = { pendingShortcutAction = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingShortcutAction = intent.action
    }

    override fun onResume() {
        super.onResume()
        if (::inAppUpdateDelegate.isInitialized) {
            inAppUpdateDelegate.onResume()
        }
    }

    override fun onStop() {
        super.onStop()
        // Permissions, enabled calendars and events may have changed while the app was open.
        UpcomingEventWidgetRefresh.refreshNow(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::inAppUpdateDelegate.isInitialized) {
            inAppUpdateDelegate.onDestroy()
        }
    }
}

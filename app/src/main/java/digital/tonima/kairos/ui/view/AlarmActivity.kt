package digital.tonima.kairos.ui.view

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import digital.tonima.core.analytics.Analytics
import digital.tonima.core.delegates.ProUserProvider
import digital.tonima.core.di.AlarmBannerAdUnitId
import digital.tonima.core.receiver.AlarmReceiver
import digital.tonima.core.service.AlarmSoundAndVibrateService
import digital.tonima.core.viewmodel.AlarmIntent
import digital.tonima.core.viewmodel.AlarmSideEffect
import digital.tonima.core.viewmodel.AlarmViewModel
import digital.tonima.kairos.core.R
import digital.tonima.kairos.core.ads.components.AdBannerView
import digital.tonima.kairos.core.model.AlarmChallengeType
import digital.tonima.kairos.core.ui.theme.KairosTheme
import digital.tonima.kairos.ui.components.AlarmChallengeCard
import digital.tonima.kairos.ui.components.AlarmChecklistCard
import kotlinx.coroutines.launch
import logcat.logcat
import javax.inject.Inject
import kotlin.math.sqrt

@AndroidEntryPoint
class AlarmActivity : ComponentActivity() {
    @Inject
    lateinit var proUserProvider: ProUserProvider

    @Inject
    @AlarmBannerAdUnitId
    lateinit var alarmBannerAdUnitId: String

    private val viewModel: AlarmViewModel by viewModels()
    private var alarmStopped = false
    private var lastShakeTimestamp = 0L

    private val sensorManager: SensorManager? by lazy {
        getSystemService(SENSOR_SERVICE) as? SensorManager
    }
    private val nfcAdapter: NfcAdapter? by lazy {
        NfcAdapter.getDefaultAdapter(this)
    }

    private val shakeListener =
        object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (viewModel.uiState.value.challengeType != AlarmChallengeType.SHAKE) return
                val gx = event.values[0] / SensorManager.GRAVITY_EARTH
                val gy = event.values[1] / SensorManager.GRAVITY_EARTH
                val gz = event.values[2] / SensorManager.GRAVITY_EARTH
                val gForce = sqrt(gx * gx + gy * gy + gz * gz)
                val now = System.currentTimeMillis()
                if (gForce > SHAKE_THRESHOLD_G && now - lastShakeTimestamp > SHAKE_DEBOUNCE_MS) {
                    lastShakeTimestamp = now
                    viewModel.handleIntent(AlarmIntent.ShakeDetected)
                }
            }

            override fun onAccuracyChanged(
                sensor: Sensor?,
                accuracy: Int,
            ) = Unit
        }

    private val finishReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                if (intent.action == AlarmSoundAndVibrateService.ACTION_FINISH_ALARM_ACTIVITY) {
                    finish()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        super.onCreate(savedInstanceState)

        val filter = IntentFilter(AlarmSoundAndVibrateService.ACTION_FINISH_ALARM_ACTIVITY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(finishReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(finishReceiver, filter)
        }

        proUserProvider.refresh()
        initFromIntent(intent, startSoundIfRequested = savedInstanceState == null)
        collectSideEffects()

        setContent {
            val isProUser by proUserProvider.isProUser.collectAsStateWithLifecycle()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            KairosTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AdBannerView(
                            adId = alarmBannerAdUnitId,
                            isProUser = isProUser,
                        )
                        Column(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .widthIn(max = 600.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = getString(R.string.event_alarm),
                                fontSize = 24.sp,
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = uiState.eventTitle,
                                fontSize = 32.sp,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.headlineLarge,
                            )
                            Spacer(modifier = Modifier.height(48.dp))

                            if (uiState.hasMeetingUrl) {
                                Button(
                                    onClick = {
                                        viewModel.handleIntent(AlarmIntent.JoinMeeting)
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 60.dp),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                ) {
                                    Text(
                                        text = getString(R.string.disable_alarm_and_join_meeting),
                                        fontSize = 18.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            if (uiState.hasLocation) {
                                Button(
                                    onClick = { viewModel.handleIntent(AlarmIntent.OpenMap) },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 60.dp),
                                ) {
                                    Text(
                                        text = getString(R.string.open_map_label),
                                        fontSize = 18.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            if (uiState.hasMeetingUrl) {
                                androidx.compose.material3.OutlinedButton(
                                    onClick = {
                                        uiState.meetingUrl?.let { url ->
                                            val clipboard =
                                                getSystemService(
                                                    CLIPBOARD_SERVICE,
                                                ) as android.content.ClipboardManager
                                            val clip = android.content.ClipData.newPlainText("Meeting Link", url)
                                            clipboard.setPrimaryClip(clip)
                                            android.widget.Toast.makeText(
                                                this@AlarmActivity,
                                                getString(R.string.link_copied),
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 60.dp),
                                ) {
                                    Text(
                                        text = getString(R.string.copy_meeting_link),
                                        fontSize = 18.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            AlarmChecklistCard(
                                items = uiState.checklistItems,
                                onToggleItem = { id, checked ->
                                    viewModel.handleIntent(AlarmIntent.ToggleChecklistItem(id, checked))
                                },
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            AlarmChallengeCard(
                                uiState = uiState,
                                onMathInputChanged = { viewModel.handleIntent(AlarmIntent.UpdateMathInput(it)) },
                                onSubmitMath = { viewModel.handleIntent(AlarmIntent.SubmitMathAnswer) },
                                onCodeInputChanged = { viewModel.handleIntent(AlarmIntent.UpdateCodeInput(it)) },
                                onSubmitCode = { viewModel.handleIntent(AlarmIntent.SubmitTagOrCode(it)) },
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.handleIntent(AlarmIntent.Snooze)
                                    },
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 60.dp),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                        ),
                                ) {
                                    Text(
                                        text = getString(R.string.snooze),
                                        fontSize = 18.sp,
                                    )
                                }

                                Button(
                                    onClick = {
                                        viewModel.handleIntent(AlarmIntent.Stop)
                                    },
                                    enabled = uiState.challengeSolved,
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 60.dp),
                                ) {
                                    Text(
                                        text = getString(R.string.stop),
                                        fontSize = 18.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun collectSideEffects() {
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                state.sideEffects.forEach { effect ->
                    when (effect) {
                        AlarmSideEffect.FinishScreen -> {
                            alarmStopped = true
                            AlarmSoundAndVibrateService.stopAlarm(
                                this@AlarmActivity,
                                Analytics.SOURCE_ACTIVITY,
                                viewModel.uiState.value.uniqueId,
                            )
                            viewModel.onSideEffectConsumed(effect)
                            finish()
                        }
                        is AlarmSideEffect.OpenMeetingUrl -> {
                            try {
                                startActivity(
                                    Intent(Intent.ACTION_VIEW, effect.url.toUri()),
                                )
                            } catch (e: Exception) {
                                logcat { "Failed to open meeting URL: ${e.message}" }
                            }
                            viewModel.onSideEffectConsumed(effect)
                        }
                        is AlarmSideEffect.OpenMapUrl -> {
                            try {
                                val uri = "google.navigation:q=${Uri.encode(effect.location)}".toUri()
                                val mapIntent =
                                    Intent(Intent.ACTION_VIEW, uri).apply {
                                        setPackage("com.google.android.apps.maps")
                                    }
                                startActivity(mapIntent)
                            } catch (e: Exception) {
                                logcat { "Failed to open navigation intent: ${e.message}" }
                                try {
                                    startActivity(
                                        Intent(Intent.ACTION_VIEW, "geo:0,0?q=${Uri.encode(effect.location)}".toUri()),
                                    )
                                } catch (inner: Exception) {
                                    logcat { "Failed to open geo intent: ${inner.message}" }
                                }
                            }
                            viewModel.onSideEffectConsumed(effect)
                        }
                        is AlarmSideEffect.SendSnoozeBroadcast -> {
                            val snoozeIntent =
                                Intent(this@AlarmActivity, AlarmReceiver::class.java).apply {
                                    action = AlarmReceiver.ACTION_SNOOZE
                                    putExtra(AlarmReceiver.EXTRA_SOURCE, Analytics.SOURCE_ACTIVITY)
                                    putExtra(AlarmReceiver.EXTRA_EVENT_TITLE, effect.eventTitle)
                                    putExtra(AlarmReceiver.EXTRA_UNIQUE_ID, effect.uniqueId)
                                    putExtra(AlarmReceiver.EXTRA_EVENT_ID, effect.eventId)
                                    putExtra(AlarmReceiver.EXTRA_EVENT_START_TIME, effect.startTime)
                                    putExtra(AlarmReceiver.EXTRA_MEETING_URL, effect.meetingUrl)
                                    putExtra(AlarmReceiver.EXTRA_EVENT_LOCATION, effect.eventLocation)
                                    putExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, effect.eventEndTime)
                                }
                            sendBroadcast(snoozeIntent)
                            viewModel.onSideEffectConsumed(effect)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accelerometer != null) {
            sensorManager?.registerListener(shakeListener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        }
        nfcAdapter?.let { adapter ->
            val nfcIntent =
                Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pendingIntent =
                PendingIntent.getActivity(
                    this,
                    0,
                    nfcIntent,
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            try {
                adapter.enableForegroundDispatch(this, pendingIntent, null, null)
            } catch (e: Exception) {
                logcat { "NFC foreground dispatch unavailable: ${e.message}" }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(shakeListener)
        try {
            nfcAdapter?.disableForegroundDispatch(this)
        } catch (e: Exception) {
            logcat { "NFC disableForegroundDispatch failed: ${e.message}" }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val tagId = intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)
        if (tagId != null) {
            val hex = tagId.joinToString("") { "%02X".format(it) }
            viewModel.handleIntent(AlarmIntent.SubmitTagOrCode(hex))
            return
        }
        setIntent(intent)
        alarmStopped = false
        initFromIntent(intent, startSoundIfRequested = true)
    }

    private fun initFromIntent(
        intent: Intent,
        startSoundIfRequested: Boolean,
    ) {
        viewModel.handleIntent(
            AlarmIntent.Init(
                eventTitle =
                    intent.getStringExtra(AlarmReceiver.EXTRA_EVENT_TITLE)
                        ?: getString(R.string.upcoming_event),
                uniqueId = intent.getIntExtra(AlarmReceiver.EXTRA_UNIQUE_ID, -1),
                eventId = intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_ID, -1L),
                startTime = intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_START_TIME, -1L),
                meetingUrl = intent.getStringExtra(AlarmReceiver.EXTRA_MEETING_URL),
                eventLocation = intent.getStringExtra(AlarmReceiver.EXTRA_EVENT_LOCATION),
                eventEndTime = intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, -1L),
                challengeTypeName = intent.getStringExtra(AlarmReceiver.EXTRA_CHALLENGE_TYPE),
            ),
        )

        if (startSoundIfRequested &&
            intent.getBooleanExtra(AlarmSoundAndVibrateService.EXTRA_START_ALARM_SOUND, false)
        ) {
            AlarmSoundAndVibrateService.startAlarm(
                this,
                intent.getStringExtra(AlarmReceiver.EXTRA_EVENT_TITLE),
                intent.getIntExtra(AlarmReceiver.EXTRA_UNIQUE_ID, -1),
                intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_ID, -1L),
                intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_START_TIME, -1L),
                intent.getStringExtra(AlarmReceiver.EXTRA_MEETING_URL),
                intent.getStringExtra(AlarmReceiver.EXTRA_EVENT_LOCATION),
                intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_END_TIME, -1L),
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(finishReceiver)
        } catch (e: IllegalArgumentException) {
            logcat { e.stackTraceToString() }
        }
        if (viewModel.didUserStopAlarm && !alarmStopped) {
            AlarmSoundAndVibrateService.stopAlarm(
                this,
                Analytics.SOURCE_ACTIVITY,
                viewModel.uiState.value.uniqueId,
            )
        }
    }

    private companion object {
        const val SHAKE_THRESHOLD_G = 2.2f
        const val SHAKE_DEBOUNCE_MS = 300L
    }
}

package digital.tonima.kairos.wear.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

object WearOnBodyDetector {
    private const val SENSOR_TIMEOUT_MS = 600L

    /**
     * Returns true if the watch is currently on-body or if the hardware sensor is unavailable
     * (failing open so alarms are never silently dropped on devices/emulators without the sensor).
     */
    suspend fun isWatchOnWrist(context: Context): Boolean {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT)
        var onWrist = true
        if (sensorManager != null && sensor != null) {
            val result = CompletableDeferred<Boolean>()
            val listener =
                object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        result.complete(event.values.firstOrNull()?.let { it != 0f } ?: true)
                    }

                    override fun onAccuracyChanged(
                        sensor: Sensor?,
                        accuracy: Int,
                    ) = Unit
                }
            if (sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
                onWrist =
                    try {
                        withTimeoutOrNull(SENSOR_TIMEOUT_MS) { result.await() } ?: true
                    } finally {
                        sensorManager.unregisterListener(listener)
                    }
            }
        }
        return onWrist
    }
}

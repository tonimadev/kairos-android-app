package digital.tonima.kairos.core.model

fun isAlarmPausedAt(
    pauseUntilEpochMillis: Long?,
    targetTimeMillis: Long,
): Boolean = pauseUntilEpochMillis != null && targetTimeMillis < pauseUntilEpochMillis

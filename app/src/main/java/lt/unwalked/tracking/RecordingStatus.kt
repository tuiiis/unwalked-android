package lt.unwalked.tracking

sealed interface RecordingStatus {
    data object Off : RecordingStatus
    data object Healthy : RecordingStatus
    data class Stopped(val minutesWithoutFix: Long, val reason: GapReason) : RecordingStatus
}

data class Gap(val from: Long, val to: Long)

object RecordingStatusRules {
    const val STALE_MINUTES = 10L
    const val STALE_MILLIS = STALE_MINUTES * 60_000

    fun evaluate(
        recordingEnabled: Boolean,
        lastFixMillis: Long?,
        recordingSinceMillis: Long,
        nowMillis: Long,
        reason: GapReason,
        snoozedUntil: Long,
    ): RecordingStatus {
        if (!recordingEnabled) return RecordingStatus.Off
        if (nowMillis < snoozedUntil) return RecordingStatus.Healthy
        val gap = gapBefore(nowMillis, lastFixMillis, recordingSinceMillis) ?: return RecordingStatus.Healthy
        return RecordingStatus.Stopped((gap.to - gap.from) / 60_000, reason)
    }

    fun gapBefore(timeMillis: Long, lastFixMillis: Long?, recordingSinceMillis: Long): Gap? {
        val reference = maxOf(lastFixMillis ?: 0L, recordingSinceMillis)
        return if (reference > 0 && timeMillis - reference >= STALE_MILLIS) Gap(reference, timeMillis) else null
    }

    fun nextCheck(nowMillis: Long, lastFixMillis: Long?, recordingSinceMillis: Long): Long {
        val limit = maxOf(lastFixMillis ?: 0L, recordingSinceMillis) + STALE_MILLIS
        return if (limit > nowMillis) limit else nowMillis + STALE_MILLIS
    }
}

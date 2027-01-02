package lt.unwalked.tracking

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import lt.unwalked.data.settings.Preferences

class GapWatch(
    private val context: Context,
    private val preferences: Preferences,
    private val lastFix: Flow<Long?>,
    private val notice: GapNotice = GapNotice(context),
    private val reason: () -> GapReason = { GapReason.of(context) },
    private val now: () -> Long = System::currentTimeMillis,
) {
    suspend fun start() = schedule(context, RecordingStatusRules.nextCheck(now(), lastFix.first(), preferences.recordingSince))

    suspend fun check() {
        val time = now()
        val last = lastFix.first()
        val since = preferences.recordingSince
        val status = RecordingStatusRules.evaluate(preferences.recording.value, last, since, time, reason(), preferences.reminderSnoozedUntil.value)
        if (status == RecordingStatus.Off) return
        if (status is RecordingStatus.Stopped) {
            val from = maxOf(last ?: 0L, since)
            if (preferences.gapNotified != from) {
                notice.stopped(from, time, status.reason)
                preferences.gapNotified = from
            }
        }
        schedule(context, RecordingStatusRules.nextCheck(time, last, since))
    }

    companion object {
        fun schedule(context: Context, atMillis: Long) {
            context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, alarm(context))
        }

        fun stop(context: Context) {
            context.getSystemService(AlarmManager::class.java).cancel(alarm(context))
            GapNotice(context).cancel()
        }

        private fun alarm(context: Context): PendingIntent =
            PendingIntent.getBroadcast(context, 0, Intent(context, GapReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
    }
}

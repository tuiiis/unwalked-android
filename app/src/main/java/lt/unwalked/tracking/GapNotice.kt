package lt.unwalked.tracking

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import lt.unwalked.MainActivity
import lt.unwalked.R

class GapNotice(private val context: Context, private val zone: ZoneId = ZoneId.systemDefault()) {
    fun stopped(since: Long, now: Long, reason: GapReason) {
        val settings = PendingIntent.getActivity(context, reason.ordinal, reason.settings(context), PendingIntent.FLAG_IMMUTABLE)
        show(
            builder(context.getString(R.string.gap_stopped_title, moment(since, now)), "${reason.explanation} ${context.getString(R.string.gap_on_map)}")
                .addAction(0, reason.fix, settings)
                .build(),
        )
    }

    fun ended(gap: Gap) {
        show(
            builder(context.getString(R.string.gap_ended_title, moment(gap.from, gap.to), moment(gap.to, gap.to)), context.getString(R.string.gap_ended_text))
                .setSilent(true)
                .build(),
        )
    }

    fun cancel() = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private fun builder(title: String, text: String): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_walk)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
    }

    private fun show(notification: Notification) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, context.getString(R.string.channel_gaps), NotificationManager.IMPORTANCE_DEFAULT))
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun moment(millis: Long, near: Long): String {
        val time = Instant.ofEpochMilli(millis).atZone(zone)
        val sameDay = time.toLocalDate() == Instant.ofEpochMilli(near).atZone(zone).toLocalDate()
        return time.format(DateTimeFormatter.ofPattern(if (sameDay) "HH:mm" else "d MMM, HH:mm", Locale.ENGLISH))
    }

    private companion object {
        const val CHANNEL_ID = "gaps"
        const val NOTIFICATION_ID = 2
    }
}

package lt.ehu.unwalked.data.feedback

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import lt.ehu.unwalked.MainActivity
import lt.ehu.unwalked.R
import lt.ehu.unwalked.data.local.GuessedVisitEntity

class VisitQuestions(private val context: Context) {
    fun ask(visits: List<GuessedVisitEntity>) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, context.getString(R.string.channel_study), NotificationManager.IMPORTANCE_DEFAULT))
        visits.forEach { visit ->
            val open = PendingIntent.getActivity(
                context,
                visit.placeId.hashCode(),
                Intent(context, MainActivity::class.java).putExtra(EXTRA_PLACE, visit.placeId).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_walk)
                .setContentTitle(context.getString(R.string.study_question_title, visit.name))
                .setContentText(context.getString(R.string.study_question_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(visit.placeId.hashCode(), notification) }
        }
    }

    companion object {
        const val EXTRA_PLACE = "ask_visit"
        private const val CHANNEL_ID = "study"
    }
}

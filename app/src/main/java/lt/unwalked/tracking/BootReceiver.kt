package lt.unwalked.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import lt.unwalked.UnwalkedApplication

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as UnwalkedApplication).container
        if (!container.preferences.recording.value) return
        GapWatch.schedule(context, System.currentTimeMillis() + RecordingStatusRules.STALE_MILLIS)
        if (Permissions.hasLocation(context)) LocationService.start(context)
    }
}

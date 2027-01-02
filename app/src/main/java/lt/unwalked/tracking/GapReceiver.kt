package lt.unwalked.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import lt.unwalked.UnwalkedApplication
import lt.unwalked.core.error.launchCatching

class GapReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as UnwalkedApplication).container
        val pending = goAsync()
        container.background.launchCatching(container.errors) { container.gapWatch.check() }.invokeOnCompletion { pending.finish() }
    }
}

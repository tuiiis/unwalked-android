package lt.ehu.unwalked.tracking

import android.annotation.SuppressLint
import android.content.Context
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import lt.ehu.unwalked.domain.recommendation.HabitualPoint

class CurrentPosition(private val context: Context, private val lastRecorded: suspend () -> HabitualPoint?) {
    @SuppressLint("MissingPermission")
    suspend fun get(): HabitualPoint? {
        if (Permissions.hasLocation(context)) {
            val fix = runCatching {
                withTimeoutOrNull(TIMEOUT_MILLIS) {
                    LocationServices.getFusedLocationProviderClient(context).getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                }
            }.getOrNull()
            if (fix != null) return HabitualPoint(fix.latitude, fix.longitude)
        }
        return lastRecorded()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
    }
}

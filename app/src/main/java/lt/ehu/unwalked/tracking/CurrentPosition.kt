package lt.ehu.unwalked.tracking

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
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

    @SuppressLint("MissingPermission")
    suspend fun quick(): HabitualPoint? {
        if (Permissions.hasLocation(context)) {
            val last = runCatching { LocationServices.getFusedLocationProviderClient(context).lastLocation.await() }.getOrNull()
            if (last != null) return HabitualPoint(last.latitude, last.longitude)
        }
        return lastRecorded()
    }

    @SuppressLint("MissingPermission")
    fun updates(): Flow<HabitualPoint> = callbackFlow {
        if (!Permissions.hasLocation(context)) {
            close()
            return@callbackFlow
        }
        val client = LocationServices.getFusedLocationProviderClient(context)
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(HabitualPoint(it.latitude, it.longitude)) }
            }
        }
        client.lastLocation.addOnSuccessListener { last -> last?.let { trySend(HabitualPoint(it.latitude, it.longitude)) } }
        client.requestLocationUpdates(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_MILLIS).build(), callback, Looper.getMainLooper())
        awaitClose { client.removeLocationUpdates(callback) }
    }

    private companion object {
        const val UPDATE_MILLIS = 3_000L
        const val TIMEOUT_MILLIS = 5_000L
    }
}

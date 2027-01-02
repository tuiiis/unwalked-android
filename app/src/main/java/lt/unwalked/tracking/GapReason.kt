package lt.unwalked.tracking

import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.location.LocationManagerCompat

enum class GapReason(val explanation: String, val fix: String) {
    NoPermission("Unwalked is not allowed to use your location.", "Open permissions"),
    LocationOff("Location is off on this phone.", "Turn on location"),
    BatterySaver("Battery saver is on, so the phone paused location.", "Turn off battery saver"),
    Unknown("The phone has not sent a location for a while.", "Check location settings"),
    ;

    fun settings(context: Context): Intent = when (this) {
        NoPermission -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        BatterySaver -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        LocationOff, Unknown -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    }

    companion object {
        fun of(context: Context): GapReason = when {
            !Permissions.hasLocation(context) -> NoPermission
            context.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) == false -> LocationOff
            context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true -> BatterySaver
            else -> Unknown
        }
    }
}

package lt.ehu.unwalked.tracking

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale
import lt.ehu.unwalked.domain.geo.CountryCentres
import lt.ehu.unwalked.domain.route.LatLon

class StartingPoint(private val context: Context) {
    suspend fun guess(): LatLon? =
        CurrentPosition(context) { null }.quick()?.let { LatLon(it.lat, it.lon) } ?: country()

    fun country(): LatLon? {
        val phone = context.getSystemService(TelephonyManager::class.java)
        return CountryCentres.first(listOf(phone?.networkCountryIso, phone?.simCountryIso, Locale.getDefault().country))
    }
}

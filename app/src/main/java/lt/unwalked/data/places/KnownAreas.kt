package lt.unwalked.data.places

import android.content.SharedPreferences
import androidx.core.content.edit

interface KnownAreas {
    fun isReady(area: String): Boolean

    fun markReady(area: String)

    fun clear()

    class InMemory : KnownAreas {
        private val ready = mutableSetOf<String>()

        override fun isReady(area: String) = area in ready

        override fun markReady(area: String) {
            ready += area
        }

        override fun clear() = ready.clear()
    }
}

class StoredAreas(private val prefs: SharedPreferences, private val now: () -> Long = System::currentTimeMillis) : KnownAreas {
    override fun isReady(area: String): Boolean = now() - prefs.getLong(area, Long.MIN_VALUE / 2) < KEEP_MILLIS

    override fun markReady(area: String) = prefs.edit { putLong(area, now()) }

    override fun clear() = prefs.edit { clear() }

    private companion object {
        const val KEEP_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}

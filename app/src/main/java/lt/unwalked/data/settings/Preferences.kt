package lt.unwalked.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import lt.unwalked.data.share.SharedLink
import lt.unwalked.data.share.SharedLinks
import lt.unwalked.domain.recommendation.Interest
import lt.unwalked.domain.stats.Period
import lt.unwalked.domain.validation.WalkLength

enum class Retention(val label: String, val days: Long?) {
    Forever("Forever", null),
    Year("1 year", 365),
    Quarter("3 months", 90),
}

class Preferences(context: Context, suffix: String = "") {
    private val prefs = context.getSharedPreferences("preferences$suffix", Context.MODE_PRIVATE)

    private val mutableStudyConsent = MutableStateFlow(prefs.getBoolean(STUDY, false))
    private val mutableRetention = MutableStateFlow(Retention.valueOf(prefs.getString(RETENTION, Retention.Forever.name)!!))
    private val mutableRecording = MutableStateFlow(prefs.getBoolean(RECORDING, false))
    private val mutableSnoozedUntil = MutableStateFlow(prefs.getLong(SNOOZE, 0L))
    private val mutableAlwaysAsked = MutableStateFlow(prefs.getBoolean(ALWAYS_ASKED, false))
    private val mutableFoundSomethingNew = MutableStateFlow(prefs.getBoolean(FOUND_NEW, false))
    private val mutablePeriod = MutableStateFlow(prefs.getString(PERIOD, null)?.let { name -> Period.entries.firstOrNull { it.name == name } } ?: Period.Year)
    private val mutableInterests = MutableStateFlow(
        prefs.getStringSet(INTERESTS, emptySet()).orEmpty().mapNotNull(Interest::stored).toSet(),
    )
    private val mutableSharedLinks = MutableStateFlow(SharedLinks.read(prefs.getString(SHARED_LINKS, null)))

    val studyConsent: StateFlow<Boolean> = mutableStudyConsent.asStateFlow()
    val retention: StateFlow<Retention> = mutableRetention.asStateFlow()
    val recording: StateFlow<Boolean> = mutableRecording.asStateFlow()
    val reminderSnoozedUntil: StateFlow<Long> = mutableSnoozedUntil.asStateFlow()
    val alwaysAsked: StateFlow<Boolean> = mutableAlwaysAsked.asStateFlow()
    val foundSomethingNew: StateFlow<Boolean> = mutableFoundSomethingNew.asStateFlow()
    val interests: StateFlow<Set<Interest>> = mutableInterests.asStateFlow()
    val period: StateFlow<Period> = mutablePeriod.asStateFlow()
    val sharedLinks: StateFlow<List<SharedLink>> = mutableSharedLinks.asStateFlow()
    val interestsAsked: Boolean get() = prefs.getBoolean(INTERESTS_ASKED, false)

    val usualWalkKm: Double get() = prefs.getFloat(USUAL_WALK, WalkLength.DEFAULT_KM.toFloat()).toDouble()

    val recordingSince: Long get() = prefs.getLong(RECORDING_SINCE, 0L)
    var gapNotified: Long
        get() = prefs.getLong(GAP_NOTIFIED, 0L)
        set(value) = prefs.edit { putLong(GAP_NOTIFIED, value) }

    fun setStudyConsent(value: Boolean) = save(mutableStudyConsent, value) { putBoolean(STUDY, it) }
    fun setRecording(value: Boolean, now: Long = System.currentTimeMillis()) {
        if (value && !recording.value) prefs.edit { putLong(RECORDING_SINCE, now) }
        save(mutableRecording, value) { putBoolean(RECORDING, it) }
    }
    fun setAlwaysAsked(value: Boolean) = save(mutableAlwaysAsked, value) { putBoolean(ALWAYS_ASKED, it) }
    fun setFoundSomethingNew(value: Boolean) = save(mutableFoundSomethingNew, value) { putBoolean(FOUND_NEW, it) }
    fun setInterests(value: Set<Interest>) = save(mutableInterests, value) { putStringSet(INTERESTS, it.map(Interest::name).toSet()).putBoolean(INTERESTS_ASKED, true) }
    fun setPeriod(value: Period) = save(mutablePeriod, value) { putString(PERIOD, it.name) }
    fun setRetention(value: Retention) = save(mutableRetention, value) { putString(RETENTION, it.name) }
    fun addSharedLink(link: SharedLink) = setSharedLinks(listOf(link) + sharedLinks.value)
    fun removeSharedLink(link: SharedLink) = setSharedLinks(sharedLinks.value.filterNot { it.id == link.id })
    fun snoozeReminderUntil(millis: Long) = save(mutableSnoozedUntil, millis) { putLong(SNOOZE, it) }
    fun setUsualWalkKm(value: Double) = prefs.edit { putFloat(USUAL_WALK, value.toFloat()) }
    fun skipInterests() = prefs.edit { putBoolean(INTERESTS_ASKED, true) }

    fun clear() {
        prefs.edit { clear() }
        mutableStudyConsent.value = false
        mutableRetention.value = Retention.Forever
        mutableRecording.value = false
        mutableSnoozedUntil.value = 0L
        mutableAlwaysAsked.value = false
        mutableFoundSomethingNew.value = false
        mutableInterests.value = emptySet()
        mutablePeriod.value = Period.Year
        mutableSharedLinks.value = emptyList()
    }

    private fun setSharedLinks(links: List<SharedLink>) = save(mutableSharedLinks, links) { putString(SHARED_LINKS, SharedLinks.write(it)) }

    private fun <T> save(flow: MutableStateFlow<T>, value: T, write: SharedPreferences.Editor.(T) -> Unit) {
        prefs.edit { write(value) }
        flow.value = value
    }

    private companion object {
        const val STUDY = "study_consent"
        const val RETENTION = "retention"
        const val RECORDING = "recording"
        const val RECORDING_SINCE = "recording_since"
        const val GAP_NOTIFIED = "gap_notified"
        const val SNOOZE = "reminder_snoozed_until"
        const val ALWAYS_ASKED = "always_location_asked"
        const val FOUND_NEW = "found_something_new"
        const val INTERESTS = "interests"
        const val USUAL_WALK = "usual_walk_km"
        const val INTERESTS_ASKED = "interests_asked"
        const val PERIOD = "period"
        const val SHARED_LINKS = "shared_links"
    }
}

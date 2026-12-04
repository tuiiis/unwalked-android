package lt.unwalked.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val mutableFoundSomethingNew = MutableStateFlow(prefs.getBoolean(FOUND_NEW, false))
    private val mutablePeriod = MutableStateFlow(prefs.getString(PERIOD, null)?.let { name -> Period.entries.firstOrNull { it.name == name } } ?: Period.Year)
    private val mutableInterests = MutableStateFlow(
        prefs.getStringSet(INTERESTS, emptySet()).orEmpty().mapNotNull(Interest::stored).toSet(),
    )

    val studyConsent: StateFlow<Boolean> = mutableStudyConsent.asStateFlow()
    val retention: StateFlow<Retention> = mutableRetention.asStateFlow()
    val recording: StateFlow<Boolean> = mutableRecording.asStateFlow()
    val reminderSnoozedUntil: StateFlow<Long> = mutableSnoozedUntil.asStateFlow()
    val foundSomethingNew: StateFlow<Boolean> = mutableFoundSomethingNew.asStateFlow()
    val interests: StateFlow<Set<Interest>> = mutableInterests.asStateFlow()
    val period: StateFlow<Period> = mutablePeriod.asStateFlow()
    val interestsAsked: Boolean get() = prefs.getBoolean(INTERESTS_ASKED, false)

    val usualWalkKm: Double get() = prefs.getFloat(USUAL_WALK, WalkLength.DEFAULT_KM.toFloat()).toDouble()

    fun setStudyConsent(value: Boolean) = save(STUDY, value) { mutableStudyConsent.value = it }
    fun setRecording(value: Boolean) = save(RECORDING, value) { mutableRecording.value = it }
    fun setFoundSomethingNew(value: Boolean) = save(FOUND_NEW, value) { mutableFoundSomethingNew.value = it }

    fun setInterests(value: Set<Interest>) {
        prefs.edit().putStringSet(INTERESTS, value.map { it.name }.toSet()).putBoolean(INTERESTS_ASKED, true).apply()
        mutableInterests.value = value
    }

    fun setPeriod(value: Period) {
        prefs.edit().putString(PERIOD, value.name).apply()
        mutablePeriod.value = value
    }

    fun setUsualWalkKm(value: Double) {
        prefs.edit().putFloat(USUAL_WALK, value.toFloat()).apply()
    }

    fun skipInterests() {
        prefs.edit().putBoolean(INTERESTS_ASKED, true).apply()
    }

    fun setRetention(value: Retention) {
        prefs.edit().putString(RETENTION, value.name).apply()
        mutableRetention.value = value
    }

    fun snoozeReminderUntil(millis: Long) {
        prefs.edit().putLong(SNOOZE, millis).apply()
        mutableSnoozedUntil.value = millis
    }

    fun clear() {
        prefs.edit().clear().apply()
        mutableStudyConsent.value = false
        mutableRetention.value = Retention.Forever
        mutableRecording.value = false
        mutableSnoozedUntil.value = 0L
        mutableFoundSomethingNew.value = false
        mutableInterests.value = emptySet()
        mutablePeriod.value = Period.Year
    }

    private fun save(key: String, value: Boolean, update: (Boolean) -> Unit) {
        prefs.edit().putBoolean(key, value).apply()
        update(value)
    }

    private companion object {
        const val STUDY = "study_consent"
        const val RETENTION = "retention"
        const val RECORDING = "recording"
        const val SNOOZE = "reminder_snoozed_until"
        const val FOUND_NEW = "found_something_new"
        const val INTERESTS = "interests"
        const val USUAL_WALK = "usual_walk_km"
        const val INTERESTS_ASKED = "interests_asked"
        const val PERIOD = "period"
    }
}

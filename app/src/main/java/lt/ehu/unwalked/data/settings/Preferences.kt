package lt.ehu.unwalked.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import lt.ehu.unwalked.domain.recommendation.Interest

enum class Retention(val label: String, val days: Long?) {
    Forever("Forever", null),
    Year("1 year", 365),
    Quarter("3 months", 90),
}

enum class ThemeMode(val label: String) {
    System("Same as the phone"),
    Light("Light"),
    Dark("Dark"),
}

class Preferences(context: Context) {
    private val prefs = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)

    private val mutableStudyConsent = MutableStateFlow(prefs.getBoolean(STUDY, false))
    private val mutableRetention = MutableStateFlow(Retention.valueOf(prefs.getString(RETENTION, Retention.Forever.name)!!))
    private val mutableRecording = MutableStateFlow(prefs.getBoolean(RECORDING, false))
    private val mutableSnoozedUntil = MutableStateFlow(prefs.getLong(SNOOZE, 0L))
    private val mutableFoundSomethingNew = MutableStateFlow(prefs.getBoolean(FOUND_NEW, false))
    private val mutableTheme = MutableStateFlow(ThemeMode.entries.firstOrNull { it.name == prefs.getString(THEME, null) } ?: ThemeMode.System)
    private val mutableInterests = MutableStateFlow(
        prefs.getStringSet(INTERESTS, emptySet()).orEmpty().mapNotNull(Interest::stored).toSet(),
    )

    val studyConsent: StateFlow<Boolean> = mutableStudyConsent.asStateFlow()
    val retention: StateFlow<Retention> = mutableRetention.asStateFlow()
    val recording: StateFlow<Boolean> = mutableRecording.asStateFlow()
    val reminderSnoozedUntil: StateFlow<Long> = mutableSnoozedUntil.asStateFlow()
    val foundSomethingNew: StateFlow<Boolean> = mutableFoundSomethingNew.asStateFlow()
    val interests: StateFlow<Set<Interest>> = mutableInterests.asStateFlow()
    val theme: StateFlow<ThemeMode> = mutableTheme.asStateFlow()
    val interestsAsked: Boolean get() = prefs.getBoolean(INTERESTS_ASKED, false)

    fun setStudyConsent(value: Boolean) = save(STUDY, value) { mutableStudyConsent.value = it }
    fun setRecording(value: Boolean) = save(RECORDING, value) { mutableRecording.value = it }
    fun setFoundSomethingNew(value: Boolean) = save(FOUND_NEW, value) { mutableFoundSomethingNew.value = it }

    fun setTheme(value: ThemeMode) {
        prefs.edit().putString(THEME, value.name).apply()
        mutableTheme.value = value
    }

    fun setInterests(value: Set<Interest>) {
        prefs.edit().putStringSet(INTERESTS, value.map { it.name }.toSet()).putBoolean(INTERESTS_ASKED, true).apply()
        mutableInterests.value = value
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
        mutableTheme.value = ThemeMode.System
        mutableInterests.value = emptySet()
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
        const val THEME = "theme"
        const val INTERESTS_ASKED = "interests_asked"
    }
}

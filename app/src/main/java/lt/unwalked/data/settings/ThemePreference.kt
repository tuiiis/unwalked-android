package lt.unwalked.data.settings

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    System("Same as the phone"),
    Light("Light"),
    Dark("Dark"),
}

class ThemePreference(context: Context) {
    private val prefs = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    private val mutableTheme = MutableStateFlow(ThemeMode.entries.firstOrNull { it.name == prefs.getString(THEME, null) } ?: ThemeMode.Dark)

    val theme: StateFlow<ThemeMode> = mutableTheme.asStateFlow()

    fun setTheme(value: ThemeMode) {
        prefs.edit { putString(THEME, value.name) }
        mutableTheme.value = value
    }

    private companion object {
        const val THEME = "theme"
    }
}

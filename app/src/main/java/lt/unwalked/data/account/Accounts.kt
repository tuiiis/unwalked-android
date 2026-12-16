package lt.unwalked.data.account

import android.content.SharedPreferences
import androidx.core.content.edit
import java.security.MessageDigest

class Accounts(private val prefs: SharedPreferences) {
    val known: Boolean get() = current != null

    val suffix: String get() = current?.takeUnless { it == prefs.getString(FIRST, null) }?.let { "-$it" }.orEmpty()

    private val current: String? get() = prefs.getString(CURRENT, null)

    fun switchTo(email: String): Boolean {
        val before = suffix
        val account = key(email)
        prefs.edit {
            if (!prefs.contains(FIRST)) putString(FIRST, account)
            putString(CURRENT, account)
        }
        return suffix != before
    }

    private fun key(email: String): String =
        MessageDigest.getInstance("SHA-256").digest(email.trim().lowercase().toByteArray()).take(KEY_BYTES).joinToString("") { "%02x".format(it) }

    private companion object {
        const val FIRST = "first"
        const val CURRENT = "current"
        const val KEY_BYTES = 8
    }
}

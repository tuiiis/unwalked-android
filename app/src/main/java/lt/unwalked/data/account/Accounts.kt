package lt.unwalked.data.account

import android.content.SharedPreferences
import androidx.core.content.edit
import java.security.MessageDigest

class Accounts(private val prefs: SharedPreferences) {
    val known: Boolean get() = guest || current != null

    val guest: Boolean get() = prefs.getBoolean(GUEST, false)

    val suffix: String get() = if (guest) guestSuffix else accountSuffix

    private val guestSuffix: String get() = if (prefs.contains(FIRST)) "-guest" else ""

    private val accountSuffix: String get() = current?.takeUnless { it == prefs.getString(FIRST, null) }?.let { "-$it" }.orEmpty()

    private val current: String? get() = prefs.getString(CURRENT, null)

    fun switchTo(email: String): Boolean {
        val before = suffix
        val account = key(email)
        prefs.edit {
            if (!prefs.contains(FIRST)) putString(FIRST, account)
            putString(CURRENT, account)
            remove(GUEST)
        }
        return suffix != before
    }

    fun continueAsGuest(): Boolean {
        val before = suffix
        prefs.edit { putBoolean(GUEST, true) }
        return suffix != before
    }

    private fun key(email: String): String =
        MessageDigest.getInstance("SHA-256").digest(email.trim().lowercase().toByteArray()).take(KEY_BYTES).joinToString("") { "%02x".format(it) }

    private companion object {
        const val FIRST = "first"
        const val CURRENT = "current"
        const val GUEST = "guest"
        const val KEY_BYTES = 8
    }
}

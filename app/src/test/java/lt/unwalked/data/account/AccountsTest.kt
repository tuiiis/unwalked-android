package lt.unwalked.data.account

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AccountsTest {
    private val prefs = ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("accounts", Context.MODE_PRIVATE)
    private val accounts = Accounts(prefs)

    @Test
    fun firstAccountKeepsTheDataAlreadyOnThePhone() {
        assertFalse(accounts.switchTo("ona@example.test"))
        assertEquals("", accounts.suffix)
    }

    @Test
    fun secondAccountGetsItsOwnDataAndTheFirstGetsItsBack() {
        accounts.switchTo("ona@example.test")
        assertTrue(accounts.switchTo("jonas@example.test"))
        val jonas = accounts.suffix
        assertNotEquals("", jonas)
        assertTrue(accounts.switchTo("rasa@example.test"))
        assertNotEquals(jonas, accounts.suffix)
        assertTrue(accounts.switchTo("ona@example.test"))
        assertEquals("", accounts.suffix)
    }

    @Test
    fun sameEmailInAnotherSpellingIsTheSameAccount() {
        accounts.switchTo("ona@example.test")
        assertFalse(accounts.switchTo(" Ona@Example.test "))
    }

    @Test
    fun theAccountIsRememberedAfterARestart() {
        accounts.switchTo("ona@example.test")
        accounts.switchTo("jonas@example.test")
        assertEquals(accounts.suffix, Accounts(prefs).suffix)
    }

    @Test
    fun walksRecordedWithoutAnAccountStayWithTheFirstAccount() {
        assertFalse(accounts.continueAsGuest())
        assertTrue(accounts.guest)
        assertFalse(accounts.switchTo("ona@example.test"))
        assertFalse(accounts.guest)
        assertEquals("", accounts.suffix)
    }

    @Test
    fun aGuestNeverSeesTheDataOfAnAccount() {
        accounts.switchTo("ona@example.test")
        assertTrue(accounts.continueAsGuest())
        assertEquals("-guest", accounts.suffix)
        assertTrue(accounts.switchTo("ona@example.test"))
        assertEquals("", accounts.suffix)
        accounts.switchTo("jonas@example.test")
        assertTrue(accounts.continueAsGuest())
        assertEquals("-guest", accounts.suffix)
    }

    @Test
    fun theGuestIsRememberedAfterARestart() {
        accounts.continueAsGuest()
        assertTrue(Accounts(prefs).guest)
        assertTrue(Accounts(prefs).known)
    }
}

package lt.unwalked.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import lt.unwalked.core.ui.theme.UnwalkedTheme
import lt.unwalked.data.settings.Preferences
import lt.unwalked.feature.map.KeepRecordingDialog
import lt.unwalked.tracking.Permissions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class KeepRecordingTest {
    @get:Rule
    val compose = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun theAppMayUseLocationAfterARestart() {
        val requested = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertTrue(Permissions.ALWAYS in requested)
    }

    @Test
    fun locationWhileInUseIsNotAlways() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(Permissions.hasLocation(app))
        assertFalse(Permissions.hasAlways(app))
        shadowOf(app).grantPermissions(Permissions.ALWAYS)
        assertTrue(Permissions.hasAlways(app))
    }

    @Test
    fun theQuestionIsAskedOnce() {
        val context: Context = app
        assertFalse(Preferences(context).alwaysAsked.value)
        Preferences(context).setAlwaysAsked(true)
        assertTrue(Preferences(context).alwaysAsked.value)
    }

    @Test
    fun bothAnswersWork() {
        val answers = mutableListOf<String>()
        compose.setContent { UnwalkedTheme { KeepRecordingDialog({ answers += "continue" }, { answers += "later" }) } }
        compose.onNodeWithTag("allowAlways").performClick()
        compose.onNodeWithText("Not now").performClick()
        assertEquals(listOf("continue", "later"), answers)
    }
}

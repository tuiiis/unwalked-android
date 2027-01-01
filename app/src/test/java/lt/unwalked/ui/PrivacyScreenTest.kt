package lt.unwalked.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import lt.unwalked.core.ui.theme.UnwalkedTheme
import lt.unwalked.data.share.SharedLink
import lt.unwalked.feature.privacy.LongTask
import lt.unwalked.feature.privacy.PrivacyActions
import lt.unwalked.feature.privacy.PrivacyScreen
import lt.unwalked.feature.privacy.PrivacyUiState
import lt.unwalked.feature.privacy.TimelineExportSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class PrivacyScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun developerOptionsShowTheSampleWeek() {
        var loaded = false
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(), online = true, PrivacyActions(onSample = { loaded = true })) } }

        compose.onNodeWithText("Developer options").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Generate sample walks").performScrollTo().performClick()
        assertEquals(true, loaded)
    }

    @Test
    fun importBlocksTheScreenUntilCancelled() {
        var cancelled = 0
        var back = 0
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(task = LongTask.Timeline, busy = true), online = true, PrivacyActions(onCancelTask = { cancelled++ }, onBack = { back++ })) } }

        compose.onNodeWithText("Importing Google Timeline").assertIsDisplayed()
        Espresso.pressBackUnconditionally()
        compose.onNodeWithText("Importing Google Timeline").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancelled)
        assertEquals(0, back)
    }

    @Test
    fun importShowsTheExportStepsFirst() {
        var settings = 0
        var picker = 0
        compose.setContent {
            UnwalkedTheme { PrivacyScreen(PrivacyUiState(), online = true, PrivacyActions(onOpenLocationSettings = { settings++ }, onImportTimeline = { picker++ })) }
        }

        compose.onNodeWithText("Import Google Timeline").performScrollTo().performClick()
        TimelineExportSteps.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Open settings").performClick()
        assertEquals(1, settings)
        assertEquals(0, picker)
        compose.onNodeWithText("Choose file").performClick()
        assertEquals(1, picker)
        assertEquals(0, compose.onAllNodesWithText("Export your Timeline first").fetchSemanticsNodes().size)
    }

    @Test
    fun sampleGenerationBlocksTheScreenUntilCancelled() {
        var cancelled = 0
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(task = LongTask.Sample, busy = true), online = true, PrivacyActions(onCancelTask = { cancelled++ })) } }

        compose.onNodeWithText("Generating sample walks").assertIsDisplayed()
        Espresso.pressBackUnconditionally()
        compose.onNodeWithText("Generating sample walks").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancelled)
    }

    @Test
    fun accountIsDeletedOnlyAfterConfirmation() {
        var deleted = 0
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(), online = true, PrivacyActions(onDeleteAccount = { deleted++ })) } }

        compose.onNodeWithTag("deleteAccount").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0, deleted)
        compose.onNodeWithTag("deleteAccount").performScrollTo().performClick()
        compose.onNodeWithTag("confirmDeleteAccount").performClick()
        assertEquals(1, deleted)
    }

    @Test
    fun aSharedLinkIsDeletedOnlyAfterConfirmation() {
        val link = SharedLink("1", "Past 12 months: ~100 km of new streets", "2027-01-01")
        val deleted = mutableListOf<SharedLink>()
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(sharedLinks = listOf(link)), online = true, PrivacyActions(onDeleteLink = { deleted += it })) } }

        compose.onNodeWithTag("sharedLinks").performScrollTo().performClick()
        compose.onNodeWithText("1 January 2027").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete ${link.name}").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(deleted.isEmpty())
        compose.onNodeWithContentDescription("Delete ${link.name}").performClick()
        compose.onNodeWithTag("confirmDeleteLink").performClick()
        assertEquals(listOf(link), deleted)
    }

    @Test
    fun aSharedLinkCannotBeDeletedOffline() {
        val link = SharedLink("1", "Past month: ~20 km of new streets", "2027-01-01")
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(sharedLinks = listOf(link)), online = false, PrivacyActions()) } }

        compose.onNodeWithTag("sharedLinks").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Delete ${link.name}").assertIsNotEnabled()
        compose.onNodeWithText("Deleting a link needs an internet connection.").assertIsDisplayed()
    }

    @Test
    fun accountCannotBeDeletedOffline() {
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(), online = false, PrivacyActions()) } }

        compose.onNodeWithTag("deleteAccount").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun privacyPolicyStaysAvailable() {
        var opened = 0
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(), online = true, PrivacyActions(onPrivacyPolicy = { opened++ })) } }

        compose.onNodeWithTag("privacyPolicy").performScrollTo().performClick()
        assertEquals(1, opened)
    }

    @Test
    fun recordingCanBeTurnedOff() {
        var recording: Boolean? = null
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(recording = true), online = true, PrivacyActions(onRecording = { recording = it })) } }

        compose.onNodeWithText("Location is saved on this phone while you move").assertIsDisplayed()
        compose.onNodeWithTag("recording").performClick()
        assertEquals(false, recording)
    }

    @Test
    fun aGuestCanSignInButHasNoAccountToDelete() {
        var signIns = 0
        compose.setContent { UnwalkedTheme { PrivacyScreen(PrivacyUiState(guest = true), online = true, PrivacyActions(onSignIn = { signIns++ })) } }

        compose.onNodeWithTag("signIn").performScrollTo().performClick()
        assertEquals(1, signIns)
        assertEquals(0, compose.onAllNodesWithText("Delete account").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Sign out").fetchSemanticsNodes().size)
    }
}

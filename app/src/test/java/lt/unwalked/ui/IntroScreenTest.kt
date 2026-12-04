package lt.unwalked.ui

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import lt.unwalked.core.ui.theme.UnwalkedTheme
import lt.unwalked.domain.recommendation.Interest
import lt.unwalked.feature.intro.IntroActions
import lt.unwalked.feature.intro.IntroScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class IntroScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var done: Pair<Set<Interest>, Double>? = null
    private var asked = 0
    private var skipped = false

    private fun show(hasLocation: Boolean) = compose.setContent {
        UnwalkedTheme { IntroScreen(hasLocation, IntroActions(onAllowLocation = { asked++ }, onDone = { chosen, km -> done = chosen to km }, onSkip = { skipped = true })) }
    }

    private fun next() {
        compose.onNodeWithTag("introNext").performClick()
        compose.waitForIdle()
    }

    @Test
    fun answersAreHandedOverAtTheEnd() {
        show(hasLocation = true)
        repeat(3) { next() }
        compose.onNodeWithTag("introInterest-${Interest.entries[1].name}").performClick()
        next()
        next()
        assertEquals(setOf(Interest.entries[1]) to 3.5, done)
    }

    @Test
    fun locationIsAskedOnlyAfterItsReason() {
        show(hasLocation = false)
        compose.onNodeWithText("Allow location").assertDoesNotExist()
        repeat(2) { next() }
        next()
        assertEquals(1, asked)
        compose.onNodeWithText("Not now").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("What should we look for?").assertIsDisplayed()
    }

    @Test
    fun aLongerWalkPassesMorePlaces() {
        show(hasLocation = true)
        repeat(3) { next() }
        compose.onNodeWithTag("introInterest-${Interest.Parks.name}").performClick()
        next()
        compose.onNodeWithTag("introOnTheWay").assertTextEquals("On the way: 3 parks")
        compose.onNodeWithTag("introLength").performSemanticsAction(SemanticsActions.SetProgress) { it(5f) }
        compose.waitForIdle()
        compose.onNodeWithTag("introOnTheWay").assertTextEquals("On the way: 5 parks")
        compose.onNodeWithTag("introLength").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.waitForIdle()
        compose.onNodeWithTag("introOnTheWay").assertTextEquals("On the way: 1 park")
    }

    @Test
    fun theIntroductionCanBeSkipped() {
        show(hasLocation = false)
        compose.onNodeWithTag("skipIntro").performClick()
        assertTrue(skipped)
    }
}

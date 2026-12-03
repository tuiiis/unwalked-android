package lt.ehu.unwalked.navigation

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SwitchTabTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var nav: NavHostController

    private fun start(route: Any) = compose.setContent {
        nav = rememberNavController()
        NavHost(nav, startDestination = route) {
            composable<Interests> { Text("Interests") }
            composable<MapHome> { Text("Map") }
            composable<Stats> { Text("Stats") }
            composable<Walk> { Text("Walk") }
        }
    }

    private fun switchAround() = listOf(Stats, Walk, MapHome, Stats, Walk, MapHome).forEach { tab ->
        compose.runOnUiThread { nav.switchTab(tab) }
        compose.waitForIdle()
    }

    @Test
    fun nothingIsBehindTheMapRightAfterChoosingInterests() {
        start(Interests)
        compose.waitForIdle()
        compose.runOnUiThread { nav.navigate(MapHome) { popUpTo<Interests> { inclusive = true } } }
        compose.waitForIdle()
        switchAround()
        assertTrue(nav.currentDestination!!.hasRoute(MapHome::class))
        assertNull(nav.previousBackStackEntry)
    }

    @Test
    fun backFromATabReturnsToTheMap() {
        start(MapHome)
        compose.waitForIdle()
        switchAround()
        compose.runOnUiThread { nav.switchTab(Walk) }
        compose.waitForIdle()
        compose.runOnUiThread { nav.popBackStack() }
        compose.waitForIdle()
        assertTrue(nav.currentDestination!!.hasRoute(MapHome::class))
        assertFalse(nav.currentDestination!!.hasRoute(Walk::class))
    }

    @Test
    fun backTappedTwiceStaysOnTheMap() {
        start(MapHome)
        compose.waitForIdle()
        compose.runOnUiThread { nav.switchTab(Walk) }
        compose.waitForIdle()
        compose.runOnUiThread {
            nav.back()
            nav.back()
        }
        compose.waitForIdle()
        assertTrue(nav.currentDestination!!.hasRoute(MapHome::class))
    }
}

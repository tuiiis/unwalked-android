package lt.unwalked.tracking

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import lt.unwalked.data.settings.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class GapWatchTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = Preferences(context)
    private val lastFix = MutableStateFlow<Long?>(null)
    private val notice = GapNotice(context, ZoneId.of("UTC"))
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private var reason = GapReason.LocationOff
    private var now = at(14, 32)
    private val watch = GapWatch(context, preferences, lastFix, notice, { reason }, { now })

    private fun at(hour: Int, minute: Int, day: Int = 2) = LocalDateTime.of(2027, 1, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun shown(): Notification? = manager.activeNotifications.singleOrNull()?.notification

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    @Before
    fun record() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        preferences.setRecording(true, at(9, 0))
    }

    @Test
    fun tellsWhenRecordingStoppedAndWhy() = runTest {
        lastFix.value = at(14, 20)
        watch.check()
        assertEquals("Recording stopped at 14:20", shown()?.title())
        assertEquals("Location is off on this phone. Your map has a gap for this time.", shown()?.text())
        assertEquals("Turn on location", shown()?.actions?.single()?.title)
    }

    @Test
    fun staysQuietWhileFixesArrive() = runTest {
        lastFix.value = at(14, 30)
        watch.check()
        assertNull(shown())
        assertEquals(at(14, 40), alarms.nextScheduledAlarm?.triggerAtMs)
    }

    @Test
    fun tellsOncePerGap() = runTest {
        lastFix.value = at(14, 20)
        watch.check()
        manager.cancelAll()
        now = at(14, 45)
        watch.check()
        assertNull(shown())
        lastFix.value = at(15, 0)
        now = at(15, 11)
        reason = GapReason.BatterySaver
        watch.check()
        assertEquals("Recording stopped at 15:00", shown()?.title())
    }

    @Test
    fun stopsWatchingWhenRecordingIsTurnedOff() = runTest {
        lastFix.value = at(14, 20)
        preferences.setRecording(false)
        watch.check()
        assertNull(shown())
        assertNull(alarms.nextScheduledAlarm)
    }

    @Test
    fun namesTheGapOnceItIsOver() {
        notice.ended(Gap(at(2, 10), at(9, 15)))
        assertEquals("No recording from 02:10 to 09:15", shown()?.title())
        notice.ended(Gap(at(23, 40, day = 1), at(6, 5)))
        assertEquals("No recording from 1 Jan, 23:40 to 06:05", shown()?.title())
    }

    @Test
    fun theNoticeAboutTheEndReplacesTheWarning() = runTest {
        lastFix.value = at(14, 20)
        watch.check()
        notice.ended(Gap(at(14, 20), at(15, 0)))
        assertEquals("No recording from 14:20 to 15:00", shown()?.title())
    }
}

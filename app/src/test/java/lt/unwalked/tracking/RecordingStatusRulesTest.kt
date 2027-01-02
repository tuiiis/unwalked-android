package lt.unwalked.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordingStatusRulesTest {
    private val minute = 60_000L
    private val now = 1_000 * minute

    private fun evaluate(enabled: Boolean = true, lastFix: Long? = null, since: Long = 0, snoozedUntil: Long = 0) =
        RecordingStatusRules.evaluate(enabled, lastFix, since, now, GapReason.BatterySaver, snoozedUntil)

    @Test
    fun offWhenRecordingIsDisabled() {
        assertEquals(RecordingStatus.Off, evaluate(enabled = false))
    }

    @Test
    fun healthyWithRecentFix() {
        assertEquals(RecordingStatus.Healthy, evaluate(lastFix = now - 9 * minute))
    }

    @Test
    fun stoppedAfterTenMinutes() {
        assertEquals(RecordingStatus.Stopped(10, GapReason.BatterySaver), evaluate(lastFix = now - 10 * minute))
    }

    @Test
    fun freshStartIsNotReportedAsStopped() {
        assertEquals(RecordingStatus.Healthy, evaluate(since = now - 2 * minute))
    }

    @Test
    fun timeWithRecordingTurnedOffIsNotAGap() {
        assertEquals(RecordingStatus.Healthy, evaluate(lastFix = now - 90 * minute, since = now - 2 * minute))
    }

    @Test
    fun recordingWithoutAnyFixIsReported() {
        assertEquals(RecordingStatus.Stopped(12, GapReason.BatterySaver), evaluate(since = now - 12 * minute))
    }

    @Test
    fun snoozedReminderStaysQuiet() {
        assertEquals(RecordingStatus.Healthy, evaluate(lastFix = now - 90 * minute, snoozedUntil = now + minute))
    }

    @Test
    fun gapIsMeasuredToTheNextFix() {
        assertEquals(Gap(now - 62 * minute, now), RecordingStatusRules.gapBefore(now, now - 62 * minute, 0))
        assertNull(RecordingStatusRules.gapBefore(now, now - 5 * minute, 0))
        assertNull(RecordingStatusRules.gapBefore(now, null, 0))
    }

    @Test
    fun nextCheckComesWhenTheLimitIsReached() {
        assertEquals(now + 7 * minute, RecordingStatusRules.nextCheck(now, now - 3 * minute, 0))
        assertEquals(now + 10 * minute, RecordingStatusRules.nextCheck(now, now - 30 * minute, 0))
    }
}

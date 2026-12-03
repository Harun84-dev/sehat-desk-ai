package id.sehatdesk.mobile

import id.sehatdesk.mobile.core.Advisor
import id.sehatdesk.mobile.core.Calc
import id.sehatdesk.mobile.core.Level
import id.sehatdesk.mobile.core.Live
import id.sehatdesk.mobile.core.SessionTracker
import id.sehatdesk.mobile.prayer.PrayerTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun gazeUprightAndFlat() {
        assertEquals(0f, Calc.gazeDepressionDeg(0f, 9.81f, 0f), 0.5f)    // HP tegak
        assertEquals(90f, Calc.gazeDepressionDeg(0f, 0f, 9.81f), 0.5f)   // rebah, layar ke atas
        assertEquals(45f, Calc.gazeDepressionDeg(0f, 6.94f, 6.94f), 0.5f)
        assertTrue(Calc.isFaceDown(-9.81f))
    }

    @Test fun distanceRoundTripWithCalibration() {
        val longSide = 480
        val ipdPxAt30 = 160f
        val focal = Calc.focalNormFromCalibration(30f, ipdPxAt30, longSide)
        assertEquals(30f, Calc.distanceCm(ipdPxAt30, longSide, focal), 0.1f)
        assertEquals(60f, Calc.distanceCm(ipdPxAt30 / 2, longSide, focal), 0.1f)
    }

    @Test fun eyeBreakEvery20Min() {
        var t = 0L
        val s = SessionTracker { t }
        t = 1_000; s.onScreenOn()
        t += 19 * 60_000L; assertFalse(s.eyeBreakDue())
        t += 2 * 60_000L; assertTrue(s.eyeBreakDue()); assertFalse(s.eyeBreakDue())
        s.onScreenOff(); t += 4 * 60_000L; s.onScreenOn()          // istirahat >=3 mnt -> sesi baru
        assertEquals(0, s.sessionMin())
    }

    @Test fun advisorNeedsSustainedCondition() {
        val a = Advisor(holdSec = 5)
        val bad = Live(60f, 200f, 50, 20f, null, false, 12)
        var out = emptyList<id.sehatdesk.mobile.core.Advice>()
        repeat(4) { out = a.update(bad) }
        assertTrue(out.isEmpty())
        out = a.update(bad)
        assertEquals(Level.BAD, out.first().level)
        assertNotNull(out.find { it.id == "gaze" })
    }

    @Test fun prayerMatchesOriginalPython() {
        // Nilai acuan dihitung dari prayer.py asli (SEHAT DESK 0.2.17).
        val jkt = PrayerTimes.times(2026, 12, 3, -6.2088, 106.8456, 7.0, 8.0)
        assertEquals("04:06", jkt["Subuh"]); assertEquals("11:44", jkt["Dzuhur"])
        assertEquals("15:10", jkt["Ashar"]); assertEquals("17:58", jkt["Maghrib"]); assertEquals("19:14", jkt["Isya"])
        val sby = PrayerTimes.times(2026, 6, 21, -7.2575, 112.7521, 7.0, 5.0)
        assertEquals("04:18", sby["Subuh"]); assertEquals("11:33", sby["Dzuhur"]); assertEquals("17:24", sby["Maghrib"])
        val mks = PrayerTimes.times(2026, 3, 20, -5.1477, 119.4327, 8.0, 5.0)
        assertEquals("04:51", mks["Subuh"]); assertEquals("12:12", mks["Dzuhur"]); assertEquals("19:24", mks["Isya"])
    }
}

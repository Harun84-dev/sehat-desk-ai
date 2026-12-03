package id.sehatdesk.mobile.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.sehatdesk.mobile.MainActivity
import id.sehatdesk.mobile.Notifier
import id.sehatdesk.mobile.data.Prefs
import java.util.Calendar
import java.util.TimeZone

object PrayerScheduler {
    data class Next(val name: String, val atMs: Long)

    fun todayTimes(p: Prefs, cal: Calendar = Calendar.getInstance()): Map<String, String?> {
        val c = PrayerTimes.CITIES[p.city] ?: PrayerTimes.CITIES.getValue("Jakarta")
        val off = PrayerTimes.utcOffsetHours(c.tz, cal.timeInMillis)
        val tz = TimeZone.getTimeZone(c.tz)
        val l = Calendar.getInstance(tz).apply { timeInMillis = cal.timeInMillis }
        return PrayerTimes.times(l.get(Calendar.YEAR), l.get(Calendar.MONTH) + 1, l.get(Calendar.DAY_OF_MONTH), c.lat, c.lon, off, c.elev)
    }

    fun next(p: Prefs, nowMs: Long = System.currentTimeMillis()): Next? {
        val c = PrayerTimes.CITIES[p.city] ?: PrayerTimes.CITIES.getValue("Jakarta")
        val tz = TimeZone.getTimeZone(c.tz)
        for (dayOffset in 0..1) {
            val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs; add(Calendar.DAY_OF_MONTH, dayOffset) }
            val t = todayTimes(p, cal)
            for (n in PrayerTimes.NAMES) {
                val s = t[n] ?: continue
                val (h, m) = s.split(":").map { it.toInt() }
                val at = Calendar.getInstance(tz).apply {
                    timeInMillis = cal.timeInMillis
                    set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                if (at > nowMs) return Next(n, at)
            }
        }
        return null
    }

    /** setAlarmClock: tepat waktu & tanpa izin khusus (muncul ikon alarm di status bar). */
    fun schedule(ctx: Context) {
        val p = Prefs(ctx)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val base = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, PrayerReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(base)
        if (!p.prayer) return
        val n = next(p) ?: return
        val pi2 = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, PrayerReceiver::class.java).putExtra("name", n.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val show = PendingIntent.getActivity(ctx, 8, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        am.setAlarmClock(AlarmManager.AlarmClockInfo(n.atMs, show), pi2)
    }
}

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val name = i.getStringExtra("name") ?: return
        Notifier.adhan(ctx, name)
        PrayerScheduler.schedule(ctx)
    }
}

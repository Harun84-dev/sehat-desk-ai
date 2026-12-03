package id.sehatdesk.mobile

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.sehatdesk.mobile.data.Prefs
import id.sehatdesk.mobile.prayer.PrayerScheduler

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        PrayerScheduler.schedule(ctx)
        if (Prefs(ctx).monitoring) MonitorService.start(ctx, fromUi = false)
    }
}

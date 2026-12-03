package id.sehatdesk.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import id.sehatdesk.mobile.core.Advice

object Notifier {
    const val CH_MON = "monitor"
    const val CH_ALERT = "alert"
    const val CH_ADHAN = "adhan"
    const val ID_MON = 1
    private const val ID_ALERT = 2
    private const val ID_BREAK = 3
    private const val ID_ADHAN = 4

    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_MON, "Pemantauan (senyap)", NotificationManager.IMPORTANCE_MIN))
        nm.createNotificationChannel(NotificationChannel(CH_ALERT, "Pengingat kesehatan", NotificationManager.IMPORTANCE_HIGH)
            .apply { enableVibration(true) })
        nm.createNotificationChannel(NotificationChannel(CH_ADHAN, "Waktu salat", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun open(ctx: Context) = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun builder(ctx: Context, ch: String): Notification.Builder =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, ch) else @Suppress("DEPRECATION") Notification.Builder(ctx)

    fun monitor(ctx: Context, text: String): Notification =
        builder(ctx, CH_MON).setSmallIcon(R.drawable.ic_stat).setContentTitle("SEHAT DESK Mobile")
            .setContentText(text).setOngoing(true).setContentIntent(open(ctx)).build()

    private fun post(ctx: Context, id: Int, n: Notification) {
        try { ctx.getSystemService(NotificationManager::class.java).notify(id, n) } catch (_: SecurityException) {}
    }

    fun updateMonitor(ctx: Context, text: String) = post(ctx, ID_MON, monitor(ctx, text))

    fun advice(ctx: Context, a: Advice) = post(ctx, ID_ALERT,
        builder(ctx, CH_ALERT).setSmallIcon(R.drawable.ic_stat).setContentTitle(a.title).setContentText(a.text)
            .setStyle(Notification.BigTextStyle().bigText(a.text)).setAutoCancel(true)
            .setContentIntent(open(ctx)).apply { if (Build.VERSION.SDK_INT < 26) setPriority(Notification.PRIORITY_HIGH) }.build())

    fun eyeBreak(ctx: Context, min: Int) = post(ctx, ID_BREAK,
        builder(ctx, CH_ALERT).setSmallIcon(R.drawable.ic_stat).setContentTitle("Istirahatkan mata (20-20-20)")
            .setContentText("Sudah $min menit menatap layar. Lihat objek ±6 m selama 20 detik dan berkedip penuh.")
            .setAutoCancel(true).setContentIntent(open(ctx))
            .apply { if (Build.VERSION.SDK_INT >= 26) setTimeoutAfter(60_000) else setPriority(Notification.PRIORITY_HIGH) }.build())

    fun longBreak(ctx: Context) = post(ctx, ID_BREAK,
        builder(ctx, CH_ALERT).setSmallIcon(R.drawable.ic_stat).setContentTitle("Waktunya jeda panjang")
            .setContentText("1 jam non-stop. Letakkan HP 5–10 menit, berdiri, regangkan leher dan bahu.")
            .setAutoCancel(true).setContentIntent(open(ctx))
            .apply { if (Build.VERSION.SDK_INT < 26) setPriority(Notification.PRIORITY_HIGH) }.build())

    fun dailyLimit(ctx: Context, min: Int) = post(ctx, ID_BREAK,
        builder(ctx, CH_ALERT).setSmallIcon(R.drawable.ic_stat).setContentTitle("Batas harian tercapai")
            .setContentText("Waktu layar hari ini sudah $min menit (batas yang Anda atur).")
            .setAutoCancel(true).setContentIntent(open(ctx)).build())

    fun adhan(ctx: Context, name: String) = post(ctx, ID_ADHAN,
        builder(ctx, CH_ADHAN).setSmallIcon(R.drawable.ic_stat).setContentTitle("Waktu $name")
            .setContentText("Telah masuk waktu salat $name. Istirahatkan layar sejenak.")
            .setAutoCancel(true).setContentIntent(open(ctx))
            .apply { if (Build.VERSION.SDK_INT < 26) setPriority(Notification.PRIORITY_HIGH) }.build())
}

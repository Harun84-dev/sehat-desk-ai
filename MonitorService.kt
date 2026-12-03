package id.sehatdesk.mobile

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import id.sehatdesk.mobile.camera.FaceSampler
import id.sehatdesk.mobile.core.Advisor
import id.sehatdesk.mobile.core.Calc
import id.sehatdesk.mobile.core.Live
import id.sehatdesk.mobile.core.SessionTracker
import id.sehatdesk.mobile.core.T
import id.sehatdesk.mobile.data.Db
import id.sehatdesk.mobile.data.LiveState
import id.sehatdesk.mobile.data.Prefs
import java.util.Calendar

/**
 * Pemantau ringan. Sensor & timer HANYA aktif saat layar menyala (layar mati = nol kerja).
 * Tanpa kamera: hanya akselerometer (postur) + sensor cahaya + durasi layar.
 */
class MonitorService : LifecycleService(), SensorEventListener {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private lateinit var db: Db
    private lateinit var sm: SensorManager
    private val tracker = SessionTracker()
    private lateinit var advisor: Advisor
    private var sampler: FaceSampler? = null

    private var camAllowed = false          // true hanya bila service dipromosikan saat app terlihat
    private var calibrateCm = 0f
    private var active = false
    private val g = FloatArray(3)
    private var gValid = false
    private var lux: Float? = null
    private var lastCamAt = 0L

    // akumulator per menit
    private var secs = 0; private var gazeSum = 0f; private var gazeN = 0; private var gbad = 0
    private var luxSum = 0f; private var luxN = 0; private var dark = 0; private var glare = 0
    private var distSum = 0f; private var distN = 0; private var close = 0
    private var lastBlink: Float? = null
    private val cool = HashMap<String, Long>()
    private var limitNotified = -1L

    private val screenRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_ON) screenOn() else if (i.action == Intent.ACTION_SCREEN_OFF) screenOff()
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this); db = Db(this); sm = getSystemService(SensorManager::class.java)
        advisor = Advisor(bedHour = { prefs.bedHour })
        Notifier.channels(this)
        registerReceiver(screenRx, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
        db.purge(System.currentTimeMillis() - 30L * 86_400_000L)
        LiveState.running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.getBooleanExtra(EXTRA_UI, false) == true) camAllowed = true
        promote()
        if (intent?.action == ACTION_CALIBRATE) {
            calibrateCm = intent.getFloatExtra(EXTRA_CM, 30f)
            runBurst(forCalibration = true)
        }
        if (!prefs.monitoring) { stopSelf(); return START_NOT_STICKY }
        if (getSystemService(PowerManager::class.java).isInteractive) screenOn()
        return START_STICKY
    }

    private fun hasCam() = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** Android 14+: tipe kamera hanya boleh dimulai saat app terlihat & izin kamera ada. */
    private fun promote() {
        val cam = camAllowed && hasCam() && (prefs.camera || calibrateCm > 0f)
        val type = when {
            Build.VERSION.SDK_INT >= 34 -> 0x40000000 or (if (cam) 0x40 else 0)   // specialUse (+camera)
            Build.VERSION.SDK_INT >= 30 -> if (cam) 0x40 else 0
            else -> 0
        }
        try {
            ServiceCompat.startForeground(this, Notifier.ID_MON, Notifier.monitor(this, statusText()), type)
        } catch (e: Exception) {
            // Gagal tipe kamera (mis. dimulai di latar): turun ke mode tanpa kamera.
            camAllowed = false
            try { ServiceCompat.startForeground(this, Notifier.ID_MON, Notifier.monitor(this, statusText()),
                if (Build.VERSION.SDK_INT >= 34) 0x40000000 else 0) } catch (_: Exception) { stopSelf() }
        }
    }

    private fun statusText() = "Layar hari ini: ${LiveState.screenToday} mnt • sesi ${tracker.sessionMin()} mnt"

    // ---- layar hidup/mati ----------------------------------------------------------------
    private fun screenOn() {
        tracker.onScreenOn()
        if (active) return
        active = true
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, 500_000) }
        sm.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        h.postDelayed(tick, 1000)
    }

    private fun screenOff() {
        tracker.onScreenOff()
        if (!active) return
        active = false
        sm.unregisterListener(this)
        h.removeCallbacks(tick)
        flush()
        gValid = false; LiveState.gazeDeg = Float.NaN
    }

    // ---- sensor ------------------------------------------------------------------------
    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val a = 0.8f   // low-pass: ambil komponen gravitasi
                for (k in 0..2) g[k] = if (gValid) a * g[k] + (1 - a) * e.values[k] else e.values[k]
                gValid = true
            }
            Sensor.TYPE_LIGHT -> lux = e.values[0]
        }
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    // ---- tick 1 detik --------------------------------------------------------------------
    private val tick = object : Runnable {
        override fun run() {
            if (!active) return
            step()
            h.postDelayed(this, 1000)
        }
    }

    private fun brightnessPct(): Int = try {
        Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) * 100 / 255
    } catch (_: Exception) { 50 }

    private fun step() {
        val gaze = if (gValid) Calc.gazeDepressionDeg(g[0], g[1], g[2]) else Float.NaN
        val br = brightnessPct()
        val l = lux
        val camFresh = System.currentTimeMillis() - lastCamAt < 10 * 60_000L
        val dist = if (camFresh) LiveState.distCm else null
        val blink = if (camFresh) lastBlink else null
        LiveState.gazeDeg = gaze; LiveState.lux = l; LiveState.sessionMin = tracker.sessionMin()
        if (!camFresh) { LiveState.distCm = null; LiveState.blink = null }

        // akumulasi
        secs++
        if (!gaze.isNaN()) { gazeSum += gaze; gazeN++; if (gaze >= T.GAZE_WARN_DEG) gbad++ }
        if (l != null) { luxSum += l; luxN++; if (l < T.LUX_DARK && br >= T.BRIGHT_HIGH_PCT) dark++; if (l > T.LUX_GLARE) glare++ }
        if (dist != null) { distSum += dist; distN++; if (dist < T.DIST_WARN_CM) close++ }
        if (secs >= 60) flush()

        // pengingat durasi
        if (tracker.eyeBreakDue(prefs.eyeBreakMin)) { Notifier.eyeBreak(this, tracker.sessionMin()); db.addEvent(System.currentTimeMillis(), "eyebreak") }
        if (tracker.longBreakDue()) Notifier.longBreak(this)
        val lim = prefs.dailyLimitMin
        val today = startOfDay()
        if (lim > 0 && LiveState.screenToday >= lim && limitNotified != today) { limitNotified = today; Notifier.dailyLimit(this, LiveState.screenToday) }

        // saran kondisi (dengan jeda ulang 5 menit per jenis)
        val now = System.currentTimeMillis()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val adv = advisor.update(Live(gaze, l, br, dist, blink, gValid && Calc.isFaceDown(g[2]), hour))
        adv.firstOrNull()?.let { a ->
            if (now - (cool[a.id] ?: 0L) > 5 * 60_000L) { cool[a.id] = now; Notifier.advice(this, a) }
        }

        // kamera berkala
        if (prefs.camera && camAllowed && hasCam() && !(sampler?.busy ?: false) &&
            now - lastCamAt >= prefs.camIntervalSec * 1000L && calibrateCm == 0f) runBurst(false)
    }

    private fun runBurst(forCalibration: Boolean) {
        if (!hasCam() || !camAllowed) { LiveState.camStatus = "izin/aplikasi belum aktif"; return }
        val s = sampler ?: FaceSampler(this, this).also { sampler = it }
        if (s.busy) return
        LiveState.camStatus = "mengukur…"
        val focal = prefs.focalNorm.takeIf { it > 0f } ?: Calc.focalFromHfov(1000).div(1000f)
        s.burst(if (forCalibration) 4 else 8, focal) { r ->
            lastCamAt = System.currentTimeMillis()
            if (forCalibration) {
                val ipd = r.ipdNorm
                if (ipd != null && calibrateCm > 0f) {
                    prefs.focalNorm = Calc.focalNormFromCalibration(calibrateCm, ipd * 1000f, 1000)
                    LiveState.camStatus = "terkalibrasi"
                } else LiveState.camStatus = "kalibrasi gagal: wajah tak terdeteksi"
                calibrateCm = 0f
                promote()
            } else {
                LiveState.distCm = r.distCm; lastBlink = r.blinkPerMin; LiveState.blink = r.blinkPerMin
                LiveState.camStatus = if (r.frames == 0) "wajah tak terlihat" else "ok"
            }
        }
    }

    private fun startOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun flush() {
        if (secs > 0) {
            val t = System.currentTimeMillis() - secs * 1000L
            db.addMinute(t, secs, if (gazeN > 0) gazeSum / gazeN else null, gbad,
                if (luxN > 0) luxSum / luxN else null, dark, glare,
                if (distN > 0) distSum / distN else null, close, lastBlink)
            LiveState.screenToday = db.summary(startOfDay()).screenMin
            Notifier.updateMonitor(this, statusText())
        }
        secs = 0; gazeSum = 0f; gazeN = 0; gbad = 0; luxSum = 0f; luxN = 0; dark = 0; glare = 0
        distSum = 0f; distN = 0; close = 0
    }

    override fun onDestroy() {
        try { unregisterReceiver(screenRx) } catch (_: Exception) {}
        sm.unregisterListener(this); h.removeCallbacksAndMessages(null)
        if (active) flush()
        sampler?.close(); db.close()
        LiveState.running = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? { super.onBind(intent); return null }

    companion object {
        const val ACTION_CALIBRATE = "id.sehatdesk.mobile.CALIBRATE"
        const val EXTRA_CM = "cm"
        const val EXTRA_UI = "ui"
        fun start(ctx: Context, fromUi: Boolean, action: String? = null, cm: Float = 0f) {
            val i = Intent(ctx, MonitorService::class.java).putExtra(EXTRA_UI, fromUi)
            if (action != null) i.setAction(action).putExtra(EXTRA_CM, cm)
            ContextCompat.startForegroundService(ctx, i)
        }
    }
}

package id.sehatdesk.mobile

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.util.Linkify
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.AdapterView
import id.sehatdesk.mobile.data.Db
import id.sehatdesk.mobile.data.LiveState
import id.sehatdesk.mobile.data.Prefs
import id.sehatdesk.mobile.prayer.PrayerScheduler
import id.sehatdesk.mobile.prayer.PrayerTimes
import java.util.Calendar

/** UI programatik (tanpa XML layout, tanpa AppCompat/Compose) agar APK & RAM kecil. */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var db: Db
    private val h = Handler(Looper.getMainLooper())
    private lateinit var live: TextView
    private lateinit var today: TextView
    private lateinit var report: TextView
    private lateinit var prayerTv: TextView
    private lateinit var root: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun tv(text: String, size: Float = 15f, bold: Boolean = false, color: Int = Color.parseColor("#222222")) =
        TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(2))
        }

    private fun card(title: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        setBackgroundColor(Color.WHITE)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(dp(10), dp(8), dp(10), 0); layoutParams = lp
        elevation = dp(2).toFloat()
        addView(tv(title, 16f, true, Color.parseColor("#0E7C66")))
        root.addView(this)
    }

    private fun sw(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        text = label; isChecked = on; setOnCheckedChangeListener { _, c -> onChange(c) }
    }

    /** Baris "label  [-] nilai [+]". */
    private fun stepper(label: String, get: () -> Int, set: (Int) -> Unit, step: Int, min: Int, max: Int, fmt: (Int) -> String): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        val v = tv(fmt(get()), 15f, true)
        fun upd(d: Int) { set((get() + d).coerceIn(min, max)); v.text = fmt(get()) }
        row.addView(tv(label).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
        row.addView(Button(this).apply { text = "−"; setOnClickListener { upd(-step) } })
        row.addView(v.apply { setPadding(dp(8), 0, dp(8), 0) })
        row.addView(Button(this).apply { text = "+"; setOnClickListener { upd(step) } })
        return row
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this); db = Db(this)
        Notifier.channels(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#EEF3F1")) }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(24)) }
        scroll.addView(root); setContentView(scroll)
        root.addView(tv("SEHAT DESK Mobile", 22f, true, Color.parseColor("#0E7C66")).apply { setPadding(dp(14), dp(8), 0, 0) })

        card("Pemantauan").apply {
            addView(sw("Pantau penggunaan HP (jarak, durasi, postur, cahaya)", prefs.monitoring) { on ->
                prefs.monitoring = on
                if (on) MonitorService.start(this@MainActivity, true) else stopService(android.content.Intent(this@MainActivity, MonitorService::class.java))
            })
            addView(tv("Tanpa kamera: hanya sensor kemiringan & cahaya + durasi layar. Semua data tetap di HP (tanpa internet).", 12f, color = Color.GRAY))
        }

        today = tv(""); card("Hari ini").addView(today)
        live = tv(""); card("Kondisi saat ini").addView(live)

        card("Kamera (jarak & kedipan) — opsional").apply {
            addView(sw("Aktifkan pengukuran jarak & kedip (kamera depan, singkat berkala)", prefs.camera) { on ->
                prefs.camera = on
                if (on && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(arrayOf(Manifest.permission.CAMERA), 11)
                else MonitorService.start(this@MainActivity, true)
            })
            addView(stepper("Jeda antar pengukuran", { prefs.camIntervalSec }, { prefs.camIntervalSec = it }, 30, 30, 600) { "${it / 60}m${it % 60}d" })
            addView(Button(this@MainActivity).apply {
                text = "Kalibrasi jarak (pegang HP tepat 30 cm dari wajah)"
                setOnClickListener {
                    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(Manifest.permission.CAMERA), 12)
                    else MonitorService.start(this@MainActivity, true, MonitorService.ACTION_CALIBRATE, 30f)
                }
            })
            addView(tv("Kamera hanya menyala beberapa detik tiap pengukuran; gambar tidak disimpan. Tanpa kalibrasi jarak hanya perkiraan.", 12f, color = Color.GRAY))
        }

        card("Pengingat").apply {
            addView(stepper("Jeda mata 20-20-20 tiap", { prefs.eyeBreakMin }, { prefs.eyeBreakMin = it }, 5, 10, 40) { "$it mnt" })
            addView(stepper("Batas layar harian (0 = mati)", { prefs.dailyLimitMin }, { prefs.dailyLimitMin = it }, 30, 0, 720) { if (it == 0) "mati" else "${it / 60}j${it % 60}m" })
            addView(stepper("Peringatan larut malam mulai", { prefs.bedHour }, { prefs.bedHour = it }, 1, 19, 24) { "%02d:00".format(it % 24) })
        }

        prayerTv = tv("")
        card("Waktu salat (Kemenag, tanpa GPS/internet)").apply {
            addView(sw("Pengingat waktu salat", prefs.prayer) { prefs.prayer = it; PrayerScheduler.schedule(this@MainActivity); showPrayer() })
            val names = PrayerTimes.CITIES.keys.toList()
            addView(Spinner(this@MainActivity).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, names)
                setSelection(names.indexOf(prefs.city).coerceAtLeast(0))
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                        if (names[pos] != prefs.city) { prefs.city = names[pos]; PrayerScheduler.schedule(this@MainActivity) }
                        showPrayer()
                    }
                    override fun onNothingSelected(p: AdapterView<*>?) {}
                }
            })
            addView(prayerTv)
            addView(tv("Suara adzan: atur di Pengaturan sistem > Notifikasi > Waktu salat. Selisih ±1–2 menit dari jadwal resmi.", 12f, color = Color.GRAY))
        }

        report = tv(""); card("Laporan 7 hari").addView(report)

        card("Referensi & catatan").apply {
            addView(Button(this@MainActivity).apply { text = "Lihat referensi ilmiah"; setOnClickListener { showRefs() } })
            addView(tv("Aplikasi ini edukatif, bukan alat diagnosis. Keluhan mata/leher yang menetap: periksa ke tenaga kesehatan.", 12f, color = Color.GRAY))
        }

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
    }

    override fun onResume() {
        super.onResume()
        if (prefs.monitoring) MonitorService.start(this, true)   // promosikan service (izin kamera hanya sah saat app terlihat)
        PrayerScheduler.schedule(this)
        showPrayer(); refresh(); h.postDelayed(loop, 2000)
    }

    override fun onPause() { h.removeCallbacks(loop); super.onPause() }
    override fun onDestroy() { db.close(); super.onDestroy() }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, r: IntArray) {
        if (c == 11 || c == 12) {
            val ok = r.isNotEmpty() && r[0] == PackageManager.PERMISSION_GRANTED
            if (!ok) prefs.camera = false
            else MonitorService.start(this, true)
        }
    }

    private val loop = object : Runnable { override fun run() { refresh(); h.postDelayed(this, 2000) } }

    private fun f1(v: Float?) = if (v == null || v.isNaN()) "—" else "%.0f".format(v)

    private fun refresh() {
        val s = db.summary(startOfDay(0))
        today.text = "Waktu layar: ${s.screenMin / 60} j ${s.screenMin % 60} m\nSesi berjalan: ${LiveState.sessionMin} mnt\nJeda mata dikirim: ${s.breaks}x\n" +
            "Menit postur menunduk (≥30°): ${s.badGazeMin}\nMenit ruang gelap + layar terang: ${s.darkMin}"
        val g = LiveState.gazeDeg
        val gTxt = if (g.isNaN()) "—" else "%.0f°".format(g) + when { g >= 50 -> "  (terlalu rendah)"; g >= 30 -> "  (agak rendah)"; else -> "  (baik)" }
        val luxTxt = LiveState.lux?.let { "%.0f lux".format(it) + when { it < 10 -> " (gelap)"; it > 20000 -> " (silau)"; else -> "" } } ?: "—"
        val dist = LiveState.distCm?.let { "%.0f cm".format(it) + if (it < 35) " (dekat)" else "" } ?: "— (kamera mati/belum ada data)"
        live.text = "Sudut pandang turun: $gTxt\nCahaya sekitar: $luxTxt\nJarak mata–HP: $dist\n" +
            "Kedipan: ${LiveState.blink?.let { "%.0f /menit".format(it) } ?: "—"}\nKamera: ${LiveState.camStatus}" +
            if (prefs.focalNorm <= 0f && prefs.camera) "\n(belum dikalibrasi: jarak hanya perkiraan)" else ""
        val sb = StringBuilder()
        for (d in 0..6) {
            val x = db.summary(startOfDay(d))
            if (x.screenMin == 0 && d > 0) continue
            val date = Calendar.getInstance().apply { timeInMillis = x.dayStart }
            sb.append("%02d/%02d  layar %dj%02dm  menunduk %dm  gelap %dm  silau %dm".format(
                date.get(Calendar.DAY_OF_MONTH), date.get(Calendar.MONTH) + 1, x.screenMin / 60, x.screenMin % 60, x.badGazeMin, x.darkMin, x.glareMin))
            if (x.avgDist != null) sb.append("  jarak≈${f1(x.avgDist)}cm")
            sb.append('\n')
        }
        report.text = if (sb.isEmpty()) "Belum ada data." else sb.toString().trimEnd()
    }

    private fun startOfDay(daysAgo: Int): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_MONTH, -daysAgo)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun showPrayer() {
        val t = PrayerScheduler.todayTimes(prefs)
        val n = PrayerScheduler.next(prefs)
        prayerTv.text = PrayerTimes.NAMES.joinToString("  ") { "$it ${t[it] ?: "—"}" } +
            (if (n != null && prefs.prayer) "\nBerikutnya: ${n.name}" else "")
    }

    private fun showRefs() {
        val t = TextView(this).apply { text = Refs.TEXT; setPadding(dp(16), dp(8), dp(16), dp(8)); textSize = 13f; Linkify.addLinks(this, Linkify.WEB_URLS) }
        AlertDialog.Builder(this).setTitle("Referensi").setView(ScrollView(this).apply { addView(t) })
            .setPositiveButton("Tutup", null).show()
    }
}

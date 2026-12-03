package id.sehatdesk.mobile.core

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Ambang batas. [R#] = nomor di docs/REFERENSI.md.
 * "Heuristik" = pilihan aplikasi (bukan standar medis); ubah di sini bila perlu.
 */
object T {
    const val EYE_BREAK_MIN = 20          // [R1] aturan 20-20-20 (AAO/AOA)
    const val LONG_BREAK_MIN = 60         // heuristik: jeda panjang
    const val REST_RESET_MIN = 3          // heuristik: layar mati >=3 mnt = sesi baru
    const val DIST_WARN_CM = 35f          // [R2] studi: <35 cm disarankan dijauhkan
    const val DIST_BAD_CM = 25f           // heuristik
    const val GAZE_WARN_DEG = 30f         // heuristik, proxy kemiringan leher [R3][R4]
    const val GAZE_BAD_DEG = 50f          // heuristik
    const val LUX_DARK = 10f              // heuristik [R6]
    const val LUX_GLARE = 20000f          // heuristik (sinar matahari langsung)
    const val BRIGHT_HIGH_PCT = 40        // layar dianggap terang bila >=40%
    const val BLINK_LOW = 8f              // heuristik (kedip/menit)  [R5]
    const val IPD_MM = 63f                // rata-rata jarak antar-pupil dewasa
    const val DEFAULT_HFOV_DEG = 70.0     // perkiraan kamera depan bila belum dikalibrasi
}

object Calc {
    /**
     * Sudut pandang turun (derajat) dari gravitasi: 0 = HP tegak lurus (layar menghadap horizontal),
     * 90 = HP rebah menghadap atas (pandangan lurus ke bawah), negatif = layar menghadap bawah.
     * Ini PROXY: bila layar tegak lurus garis pandang, sudut ini ~ sudut pandang turun.
     */
    fun gazeDepressionDeg(ax: Float, ay: Float, az: Float): Float {
        val g = sqrt(ax * ax + ay * ay + az * az)
        if (g < 1f) return Float.NaN
        val s = (az / g).coerceIn(-1f, 1f)
        return Math.toDegrees(asin(s.toDouble())).toFloat()
    }

    fun isFaceDown(az: Float, g: Float = 9.81f): Boolean = az < -0.3f * g

    fun focalFromHfov(longSidePx: Int, hfovDeg: Double = T.DEFAULT_HFOV_DEG): Float =
        (longSidePx / (2.0 * tan(Math.toRadians(hfovDeg) / 2.0))).toFloat()

    /** focal ternormalisasi (focal_px / sisi_panjang_px) dari satu pengukuran jarak diketahui. */
    fun focalNormFromCalibration(knownCm: Float, ipdPx: Float, longSidePx: Int): Float =
        (ipdPx / longSidePx) * (knownCm * 10f) / T.IPD_MM

    /** Jarak mata-layar (cm), model lubang jarum; yaw dikoreksi (IPD terproyeksi mengecil). */
    fun distanceCm(ipdPx: Float, longSidePx: Int, focalNorm: Float, yawDeg: Float = 0f): Float {
        if (ipdPx <= 0f) return Float.NaN
        val yaw = yawDeg.coerceIn(-30f, 30f)
        val ipdFull = ipdPx / cos(Math.toRadians(yaw.toDouble())).toFloat()
        val focalPx = focalNorm * longSidePx
        return focalPx * T.IPD_MM / ipdFull / 10f
    }

    fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float = hypot(x2 - x1, y2 - y1)

    fun median(v: List<Float>): Float? {
        if (v.isEmpty()) return null
        val s = v.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2f
    }
}

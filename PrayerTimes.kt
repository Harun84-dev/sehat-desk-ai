package id.sehatdesk.mobile.prayer

import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Port dari prayer.py (metode Kemenag RI): Subuh 20°, Isya 18°, Ashar Syafi'i, ihtiyath +2 menit.
 * Hanya matematika: tanpa izin lokasi & internet. Akurasi ±1–2 menit; cocokkan dengan jadwal resmi.
 */
object PrayerTimes {
    const val FAJR = 20.0
    const val ISHA = 18.0
    const val HORIZON = 0.8333
    const val IHTIYATH = 2
    val NAMES = listOf("Subuh", "Dzuhur", "Ashar", "Maghrib", "Isya")

    data class City(val lat: Double, val lon: Double, val elev: Double, val tz: String)

    val CITIES: Map<String, City> = linkedMapOf(
        "Jakarta" to City(-6.2088, 106.8456, 8.0, "Asia/Jakarta"),
        "Bandung" to City(-6.9175, 107.6191, 768.0, "Asia/Jakarta"),
        "Surabaya" to City(-7.2575, 112.7521, 5.0, "Asia/Jakarta"),
        "Malang" to City(-7.9666, 112.6326, 445.0, "Asia/Jakarta"),
        "Semarang" to City(-6.9667, 110.4167, 3.0, "Asia/Jakarta"),
        "Yogyakarta" to City(-7.7956, 110.3695, 114.0, "Asia/Jakarta"),
        "Medan" to City(3.5952, 98.6722, 25.0, "Asia/Jakarta"),
        "Palembang" to City(-2.9761, 104.7754, 8.0, "Asia/Jakarta"),
        "Padang" to City(-0.9471, 100.4172, 3.0, "Asia/Jakarta"),
        "Pekanbaru" to City(0.5071, 101.4478, 12.0, "Asia/Jakarta"),
        "Banda Aceh" to City(5.5483, 95.3238, 5.0, "Asia/Jakarta"),
        "Pontianak" to City(-0.0263, 109.3425, 1.0, "Asia/Pontianak"),
        "Makassar" to City(-5.1477, 119.4327, 5.0, "Asia/Makassar"),
        "Denpasar" to City(-8.6705, 115.2126, 4.0, "Asia/Makassar"),
        "Banjarmasin" to City(-3.3194, 114.5908, 3.0, "Asia/Makassar"),
        "Balikpapan" to City(-1.2379, 116.8529, 5.0, "Asia/Makassar"),
        "Manado" to City(1.4748, 124.8421, 5.0, "Asia/Makassar"),
        "Jayapura" to City(-2.5337, 140.7181, 3.0, "Asia/Jayapura"),
        "Ambon" to City(-3.6954, 128.1814, 10.0, "Asia/Jayapura"),
    )

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)

    private fun sun(jd: Double): Pair<Double, Double> {
        val t = (jd - 2451545.0) / 36525.0
        val l0 = (280.46646 + t * (36000.76983 + t * 0.0003032)).mod(360.0)
        val m = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val mr = rad(m)
        val c = (sin(mr) * (1.914602 - t * (0.004817 + 0.000014 * t))
                + sin(2 * mr) * (0.019993 - 0.000101 * t)
                + sin(3 * mr) * 0.000289)
        val trueLong = l0 + c
        val omega = 125.04 - 1934.136 * t
        val lam = trueLong - 0.00569 - 0.00478 * sin(rad(omega))
        val eps0 = 23 + (26 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60) / 60
        val eps = eps0 + 0.00256 * cos(rad(omega))
        val decl = deg(asin(sin(rad(eps)) * sin(rad(lam))))
        val y = tan(rad(eps / 2)).pow(2)
        val l0r = rad(l0)
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
        val eqt = 4 * deg(
            y * sin(2 * l0r) - 2 * e * sin(mr) + 4 * e * y * sin(mr) * cos(2 * l0r)
                    - 0.5 * y * y * sin(4 * l0r) - 1.25 * e * e * sin(2 * mr)
        )
        return decl to eqt
    }

    private fun jd(y0: Int, m0: Int, d: Int, hourUtc: Double): Double {
        var y = y0; var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = y / 100
        val b = 2 - a + a / 4
        return (365.25 * (y + 4716)).toInt() + (30.6001 * (m + 1)).toInt() + d + b - 1524.5 + hourUtc / 24.0
    }

    private fun hourAngle(lat: Double, decl: Double, alt: Double): Double? {
        val lr = rad(lat); val dr = rad(decl)
        val c = (sin(rad(alt)) - sin(lr) * sin(dr)) / (cos(lr) * cos(dr))
        return if (c < -1 || c > 1) null else deg(acos(c))
    }

    /** y/m/d = tanggal lokal; hasil "HH:MM" per nama (Imsak, Subuh, Terbit, Dzuhur, Ashar, Maghrib, Isya). */
    fun times(y: Int, mo: Int, d: Int, lat: Double, lon: Double, utcOffsetH: Double, elev: Double = 0.0): Map<String, String?> {
        val noon = 12 - utcOffsetH
        val (decl, eqt) = sun(jd(y, mo, d, noon))
        val transit = 12 - lon / 15.0 - eqt / 60.0 + utcOffsetH
        val hz = HORIZON + 0.0347 * sqrt(maxOf(elev, 0.0))
        fun around(alt: Double, sign: Int): Double? = hourAngle(lat, decl, alt)?.let { transit + sign * it / 15.0 }
        val zen = abs(lat - decl)
        val shadow = 1.0 + tan(rad(zen))
        val asrAlt = deg(atan(1.0 / shadow))
        val raw = linkedMapOf<String, Double?>(
            "Subuh" to around(-FAJR, -1), "Terbit" to around(-hz, -1), "Dzuhur" to transit,
            "Ashar" to around(asrAlt, +1), "Maghrib" to around(-hz, +1), "Isya" to around(-ISHA, +1),
        )
        fun fmt(h: Double?, extra: Int): String? {
            if (h == null) return null
            val total = ((Math.round(h * 60).toInt() + extra) % 1440 + 1440) % 1440
            return "%02d:%02d".format(total / 60, total % 60)
        }
        val out = linkedMapOf<String, String?>()
        for ((k, v) in raw) out[k] = fmt(v, if (k == "Terbit") -IHTIYATH else IHTIYATH)
        out["Imsak"] = fmt(raw["Subuh"], IHTIYATH - 10)
        return out
    }

    fun utcOffsetHours(tzId: String, epochMs: Long): Double =
        TimeZone.getTimeZone(tzId).getOffset(epochMs) / 3_600_000.0
}

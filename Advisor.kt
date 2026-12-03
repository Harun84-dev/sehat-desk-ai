package id.sehatdesk.mobile.core

enum class Level { INFO, WARN, BAD }

data class Advice(val id: String, val level: Level, val title: String, val text: String)

/** Satu "foto" kondisi tiap detik. distCm/blink = null bila kamera mati / belum ada data. */
data class Live(
    val gazeDeg: Float,
    val lux: Float?,
    val brightnessPct: Int,
    val distCm: Float?,
    val blinkPerMin: Float?,
    val faceDown: Boolean,
    val hour: Int,
)

/**
 * Aturan saran. Kondisi harus bertahan beberapa detik sebelum memberi saran (anti-berisik).
 * Mengembalikan saran paling parah dulu.
 */
class Advisor(private val holdSec: Int = 90, private val bedHour: () -> Int = { 22 }) {
    private val held = HashMap<String, Int>()
    private var blinkLowBursts = 0
    private var lastBlinkSeen: Float? = null

    private fun hold(id: String, cond: Boolean, dt: Int): Boolean {
        val v = if (cond) (held[id] ?: 0) + dt else 0
        held[id] = v
        return v >= holdSec
    }

    fun update(l: Live, dtSec: Int = 1): List<Advice> {
        val out = ArrayList<Advice>()
        val d = l.distCm
        if (hold("dist_bad", d != null && d < T.DIST_BAD_CM, dtSec))
            out += Advice("dist", Level.BAD, "HP terlalu dekat",
                "Jarak ±${d!!.toInt()} cm. Jauhkan HP hingga ≥35 cm dan perbesar ukuran huruf.")
        else if (hold("dist_warn", d != null && d < T.DIST_WARN_CM, dtSec))
            out += Advice("dist", Level.WARN, "HP agak dekat",
                "Jarak ±${d!!.toInt()} cm. Mata lebih nyaman bila HP ≥35 cm; perbesar huruf bila perlu.")

        val g = l.gazeDeg
        if (!g.isNaN()) {
            if (hold("gaze_bad", g >= T.GAZE_BAD_DEG, dtSec))
                out += Advice("gaze", Level.BAD, "Leher terlalu menunduk",
                    "Angkat HP setinggi dada–mata, turunkan mata bukan kepala. Sandarkan siku.")
            else if (hold("gaze_warn", g >= T.GAZE_WARN_DEG, dtSec))
                out += Advice("gaze", Level.WARN, "Posisi HP terlalu rendah",
                    "Naikkan HP mendekati tinggi mata agar leher lebih tegak.")
        }
        if (hold("lying", l.faceDown, dtSec))
            out += Advice("lying", Level.WARN, "Pakai HP sambil berbaring?",
                "Berbaring cenderung membuat HP terlalu dekat dan lengan cepat lelah. Duduk bersandar bila bisa.")

        val lux = l.lux
        if (lux != null) {
            if (hold("dark", lux < T.LUX_DARK && l.brightnessPct >= T.BRIGHT_HIGH_PCT, dtSec))
                out += Advice("light", Level.WARN, "Ruangan gelap, layar terang",
                    "Layar jauh lebih terang dari sekitar membuat mata bekerja lebih keras. Nyalakan lampu atau turunkan kecerahan.")
            else if (hold("glare", lux > T.LUX_GLARE, dtSec))
                out += Advice("light", Level.INFO, "Cahaya sangat silau",
                    "Cari tempat teduh atau miringkan layar menghindari pantulan.")
        }

        val inBed = l.hour >= bedHour() || l.hour < 4
        if (hold("night", inBed, dtSec))
            out += Advice("night", Level.INFO, "Sudah larut",
                "Layar di malam hari dapat menunda kantuk. Aktifkan mode malam dan kurangi kecerahan; pertimbangkan berhenti.")

        // Kedipan: ukuran dari "burst" kamera, jadi dihitung per burst baru (bukan per detik).
        val b = l.blinkPerMin
        if (b != null && b != lastBlinkSeen) {
            lastBlinkSeen = b
            blinkLowBursts = if (b < T.BLINK_LOW) blinkLowBursts + 1 else 0
        }
        if (b == null) { blinkLowBursts = 0; lastBlinkSeen = null }
        if (blinkLowBursts >= 3)
            out += Advice("blink", Level.WARN, "Kedipan jarang",
                "Kedipan menurun saat menatap layar. Kedipkan mata penuh beberapa kali dan lihat jauh sejenak.")

        return out.sortedByDescending { it.level.ordinal }
    }
}

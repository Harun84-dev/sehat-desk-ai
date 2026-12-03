package id.sehatdesk.mobile.core

/** Durasi sesi layar menyala. Tanpa Android; jam bisa disuntik untuk uji. */
class SessionTracker(private val nowMs: () -> Long = { System.currentTimeMillis() }) {
    var screenOn = false; private set
    private var sessionStart = 0L
    private var offAt = 0L
    private var eyeK = 0
    private var longK = 0

    fun onScreenOn() {
        val n = nowMs()
        val expired = sessionStart == 0L || (offAt > 0 && n - offAt >= T.REST_RESET_MIN * 60_000L)
        if (expired) { sessionStart = n; eyeK = 0; longK = 0 }
        screenOn = true; offAt = 0
    }

    fun onScreenOff() { screenOn = false; offAt = nowMs() }

    fun sessionMin(): Int =
        if (screenOn && sessionStart > 0) ((nowMs() - sessionStart) / 60_000L).toInt() else 0

    /** true sekali tiap kelipatan [eyeMin] menit sesi berkelanjutan (20-20-20). */
    fun eyeBreakDue(eyeMin: Int = T.EYE_BREAK_MIN): Boolean {
        val k = sessionMin() / eyeMin.coerceAtLeast(5)
        if (k > eyeK) { eyeK = k; return true }
        return false
    }

    /** true sekali tiap kelipatan 60 menit. */
    fun longBreakDue(): Boolean {
        val k = sessionMin() / T.LONG_BREAK_MIN
        if (k > longK) { longK = k; return true }
        return false
    }
}

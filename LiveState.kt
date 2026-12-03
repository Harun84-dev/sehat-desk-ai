package id.sehatdesk.mobile.data

/** Nilai terbaru dari service, dibaca UI (satu proses, cukup @Volatile). */
object LiveState {
    @Volatile var gazeDeg: Float = Float.NaN
    @Volatile var lux: Float? = null
    @Volatile var distCm: Float? = null
    @Volatile var blink: Float? = null
    @Volatile var sessionMin: Int = 0
    @Volatile var screenToday: Int = 0
    @Volatile var camStatus: String = "mati"
    @Volatile var running: Boolean = false
}

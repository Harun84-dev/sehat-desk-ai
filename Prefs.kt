package id.sehatdesk.mobile.data

import android.content.Context
import android.content.SharedPreferences

class Prefs(ctx: Context) {
    private val sp: SharedPreferences = ctx.applicationContext.getSharedPreferences("sehat", Context.MODE_PRIVATE)

    var monitoring: Boolean get() = sp.getBoolean("mon", true); set(v) = sp.edit().putBoolean("mon", v).apply()
    var camera: Boolean get() = sp.getBoolean("cam", false); set(v) = sp.edit().putBoolean("cam", v).apply()
    /** Jeda antar sesi kamera singkat (detik). Makin besar = makin hemat baterai. */
    var camIntervalSec: Int get() = sp.getInt("camint", 120); set(v) = sp.edit().putInt("camint", v).apply()
    var eyeBreakMin: Int get() = sp.getInt("eye", 20); set(v) = sp.edit().putInt("eye", v).apply()
    var bedHour: Int get() = sp.getInt("bed", 22); set(v) = sp.edit().putInt("bed", v).apply()
    /** 0 = tanpa batas harian. */
    var dailyLimitMin: Int get() = sp.getInt("limit", 0); set(v) = sp.edit().putInt("limit", v).apply()
    var focalNorm: Float get() = sp.getFloat("focal", 0f); set(v) = sp.edit().putFloat("focal", v).apply()

    var prayer: Boolean get() = sp.getBoolean("pr", true); set(v) = sp.edit().putBoolean("pr", v).apply()
    var city: String get() = sp.getString("city", "Jakarta") ?: "Jakarta"; set(v) = sp.edit().putString("city", v).apply()
}

package id.sehatdesk.mobile.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class DaySummary(
    val dayStart: Long, val screenMin: Int, val avgGaze: Float?, val badGazeMin: Int,
    val darkMin: Int, val glareMin: Int, val avgDist: Float?, val closeMin: Int, val avgBlink: Float?, val breaks: Int,
)

/** SQLite kecil: satu baris per menit layar menyala (hemat ROM); disimpan 30 hari. */
class Db(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "sehat.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE m(t INTEGER PRIMARY KEY, scr INTEGER, gaze REAL, gbad INTEGER,
            lux REAL, dark INTEGER, glare INTEGER, dist REAL, close INTEGER, blink REAL)""")
        db.execSQL("CREATE TABLE ev(t INTEGER, type TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    fun addMinute(t: Long, scrSec: Int, gaze: Float?, gbadSec: Int, lux: Float?, darkSec: Int, glareSec: Int,
                  dist: Float?, closeSec: Int, blink: Float?) {
        val v = ContentValues().apply {
            put("t", t / 60_000L * 60_000L); put("scr", scrSec); put("gaze", gaze); put("gbad", gbadSec)
            put("lux", lux); put("dark", darkSec); put("glare", glareSec); put("dist", dist)
            put("close", closeSec); put("blink", blink)
        }
        writableDatabase.insertWithOnConflict("m", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun addEvent(t: Long, type: String) {
        writableDatabase.insert("ev", null, ContentValues().apply { put("t", t); put("type", type) })
    }

    fun purge(olderThanMs: Long) {
        writableDatabase.delete("m", "t<?", arrayOf(olderThanMs.toString()))
        writableDatabase.delete("ev", "t<?", arrayOf(olderThanMs.toString()))
    }

    fun summary(dayStart: Long): DaySummary {
        val end = dayStart + 86_400_000L
        val a = arrayOf(dayStart.toString(), end.toString())
        var scr = 0; var gaze: Float? = null; var gb = 0; var dk = 0; var gl = 0
        var dist: Float? = null; var cl = 0; var bl: Float? = null
        readableDatabase.rawQuery(
            "SELECT SUM(scr),AVG(gaze),SUM(gbad),SUM(dark),SUM(glare),AVG(dist),SUM(close),AVG(blink) FROM m WHERE t>=? AND t<?", a
        ).use { c ->
            if (c.moveToFirst()) {
                scr = c.getInt(0); gaze = if (c.isNull(1)) null else c.getFloat(1); gb = c.getInt(2)
                dk = c.getInt(3); gl = c.getInt(4); dist = if (c.isNull(5)) null else c.getFloat(5)
                cl = c.getInt(6); bl = if (c.isNull(7)) null else c.getFloat(7)
            }
        }
        var br = 0
        readableDatabase.rawQuery("SELECT COUNT(*) FROM ev WHERE type='break' AND t>=? AND t<?", a)
            .use { if (it.moveToFirst()) br = it.getInt(0) }
        return DaySummary(dayStart, scr / 60, gaze, gb / 60, dk / 60, gl / 60, dist, cl / 60, bl, br)
    }
}

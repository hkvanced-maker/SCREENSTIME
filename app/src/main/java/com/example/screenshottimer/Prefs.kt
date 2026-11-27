package com.example.screenshottimer

import android.content.Context
import android.view.ViewGroup

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Delays (minutes) in the list until the user edits it. */
val DEFAULT_DURATIONS = listOf(1, 5, 15, 30, 60, 180, 360, 720, 1440, 4320, 10080, 43200)

/** Persian digits: 45 -> ۴۵ */
fun faNum(n: Int): String =
    n.toString().map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")

/** 45 -> "45m", 120 -> "2h", 10080 -> "7d" */
fun shortLabel(minutes: Int): String = when {
    minutes >= 1440 && minutes % 1440 == 0 -> "${minutes / 1440}d"
    minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes}m"
}

private fun persianLabel(minutes: Int): String = when {
    minutes >= 1440 && minutes % 1440 == 0 -> "${faNum(minutes / 1440)} روز"
    minutes >= 60 && minutes % 60 == 0 -> "${faNum(minutes / 60)} ساعت"
    else -> "${faNum(minutes)} دقیقه"
}

/** Text of one delay, in the style chosen in settings ("45m" or "۴۵ دقیقه"). */
fun durationLabel(c: Context, minutes: Int): String =
    if (Prefs.shortLabels(c)) shortLabel(minutes) else persianLabel(minutes)

/** Text of the middle button. */
fun deleteLabel(c: Context, minutes: Int): String =
    if (Prefs.shortLabels(c)) shortLabel(minutes) else "حذف بعد از ${persianLabel(minutes)}"

/** Accepts "45", "45m", "2h", "3d" (Persian digits too). Returns minutes or null. */
fun parseDuration(input: String): Int? {
    val s = input.trim().lowercase().map { if (it in '۰'..'۹') '0' + (it - '۰') else it }.joinToString("")
    val m = Regex("^(\\d{1,6})\\s*([mhd]?)$").matchEntire(s) ?: return null
    val unit = when (m.groupValues[2]) {
        "h" -> 60
        "d" -> 1440
        else -> 1
    }
    val total = m.groupValues[1].toInt() * unit
    return if (total in 1..525600) total else null
}

/** All user settings in one place. */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun enabled(c: Context): Boolean = sp(c).getBoolean("enabled", false)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    /** Where the centre of the popup sits, as a fraction of the screen (0..1). */
    fun posX(c: Context): Float = sp(c).getFloat("posX", 0.75f)
    fun posY(c: Context): Float = sp(c).getFloat("posY", 0.72f)
    fun setPos(c: Context, x: Float, y: Float) = sp(c).edit().putFloat("posX", x).putFloat("posY", y).apply()

    /** How long the popup stays if nobody touches it, in seconds. */
    fun popupSeconds(c: Context): Int = sp(c).getInt("popupSeconds", 6)
    fun setPopupSeconds(c: Context, v: Int) = sp(c).edit().putInt("popupSeconds", v).apply()

    /** Delay shown on the middle button, in minutes. */
    fun defaultMinutes(c: Context): Int = sp(c).getInt("defaultMinutes", 45)
    fun setDefaultMinutes(c: Context, v: Int) = sp(c).edit().putInt("defaultMinutes", v).apply()

    /** If true, a popup that times out / is closed with X still schedules the default delay. */
    fun deleteIfIgnored(c: Context): Boolean = sp(c).getBoolean("deleteIfIgnored", false)
    fun setDeleteIfIgnored(c: Context, v: Boolean) = sp(c).edit().putBoolean("deleteIfIgnored", v).apply()

    /** true = "45m" style, false = "حذف بعد از ۴۵ دقیقه" style. */
    fun shortLabels(c: Context): Boolean = sp(c).getBoolean("shortLabels", true)
    fun setShortLabels(c: Context, v: Boolean) = sp(c).edit().putBoolean("shortLabels", v).apply()

    /** The delays offered behind the three dots (minutes, ascending). */
    fun durations(c: Context): List<Int> {
        val saved = sp(c).getString("durations", null) ?: return DEFAULT_DURATIONS
        val list = saved.split(",").mapNotNull { it.toIntOrNull() }
        return if (list.isEmpty()) DEFAULT_DURATIONS else list
    }

    fun setDurations(c: Context, v: List<Int>) =
        sp(c).edit().putString("durations", v.distinct().sorted().joinToString(",")).apply()
}

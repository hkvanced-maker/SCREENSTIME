package com.example.screenshottimer

import android.content.Context
import android.view.ViewGroup

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Delays offered when the user taps the three dots (in minutes). Edit freely. */
val DURATION_CHOICES = listOf(1, 5, 15, 30, 60, 180, 360, 720, 1440, 4320, 10080, 43200)

/** Persian digits: 45 -> ۴۵ */
fun faNum(n: Int): String =
    n.toString().map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")

fun durationLabel(minutes: Int): String = when {
    minutes >= 1440 && minutes % 1440 == 0 -> "${faNum(minutes / 1440)} روز"
    minutes >= 60 && minutes % 60 == 0 -> "${faNum(minutes / 60)} ساعت"
    else -> "${faNum(minutes)} دقیقه"
}

fun deleteLabel(minutes: Int): String = "حذف بعد از ${durationLabel(minutes)}"

/** All user settings in one place. */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun enabled(c: Context): Boolean = sp(c).getBoolean("enabled", false)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    /** 0..8 = row * 3 + column (row 0 = top, column 0 = left). Default 8 = bottom-right. */
    fun position(c: Context): Int = sp(c).getInt("position", 8)
    fun setPosition(c: Context, v: Int) = sp(c).edit().putInt("position", v).apply()

    /** Distance from the screen edge, in dp. */
    fun margin(c: Context): Int = sp(c).getInt("margin", 24)
    fun setMargin(c: Context, v: Int) = sp(c).edit().putInt("margin", v).apply()

    /** How long the popup stays if nobody touches it, in seconds. */
    fun popupSeconds(c: Context): Int = sp(c).getInt("popupSeconds", 6)
    fun setPopupSeconds(c: Context, v: Int) = sp(c).edit().putInt("popupSeconds", v).apply()

    /** Delay shown on the middle button, in minutes. */
    fun defaultMinutes(c: Context): Int = sp(c).getInt("defaultMinutes", 45)
    fun setDefaultMinutes(c: Context, v: Int) = sp(c).edit().putInt("defaultMinutes", v).apply()

    /** If true, a popup that times out / is closed with X still schedules the default delay. */
    fun deleteIfIgnored(c: Context): Boolean = sp(c).getBoolean("deleteIfIgnored", false)
    fun setDeleteIfIgnored(c: Context, v: Boolean) = sp(c).edit().putBoolean("deleteIfIgnored", v).apply()
}

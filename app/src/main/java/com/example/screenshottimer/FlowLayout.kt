package com.example.screenshottimer

import android.content.Context
import android.view.View
import android.view.ViewGroup

/** Minimal wrapping row layout (chips). Respects RTL. */
class FlowLayout(ctx: Context) : ViewGroup(ctx) {

    private val gap = (8 * ctx.resources.displayMetrics.density).toInt()

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val maxW = View.MeasureSpec.getSize(widthSpec)
        var x = 0
        var y = 0
        var rowH = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == View.GONE) continue
            c.measure(
                View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            if (x > 0 && x + c.measuredWidth > maxW) {
                x = 0
                y += rowH + gap
                rowH = 0
            }
            x += c.measuredWidth + gap
            rowH = maxOf(rowH, c.measuredHeight)
        }
        setMeasuredDimension(maxW, y + rowH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val maxW = r - l
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        var x = 0
        var y = 0
        var rowH = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == View.GONE) continue
            val w = c.measuredWidth
            if (x > 0 && x + w > maxW) {
                x = 0
                y += rowH + gap
                rowH = 0
            }
            val left = if (rtl) maxW - x - w else x
            c.layout(left, y, left + w, y + c.measuredHeight)
            x += w + gap
            rowH = maxOf(rowH, c.measuredHeight)
        }
    }
}

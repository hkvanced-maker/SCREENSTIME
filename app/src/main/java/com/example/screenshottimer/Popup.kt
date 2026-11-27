package com.example.screenshottimer

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The small bar shown over every app after a screenshot:
 *
 *     [ ⋯ ]  [ حذف بعد از ۴۵ دقیقه ]  [ ✕ ]
 *
 *  - middle button: delete the screenshot after the default delay
 *  - ⋯            : open a list of other delays (1 minute ... 30 days); one tap on an item picks it
 *  - ✕            : close the bar
 *
 * If nobody touches it, the bar closes itself after the number of seconds set in the app.
 * Closing it (✕ or timeout) keeps the screenshot, unless "delete if ignored" is switched on.
 */
class Popup(private val ctx: Context) {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val ui = Handler(Looper.getMainLooper())

    private var bar: View? = null
    private var mainButton: TextView? = null
    private var menu: View? = null
    private var target: Uri? = null      // null = test popup started from the settings screen
    private var chosen = false

    private val onTimeout = Runnable { ignore() }
    private val onFinished = Runnable { dismiss() }

    fun show(uri: Uri?) {
        ignore()                          // an older popup may still be on screen
        target = uri
        chosen = false

        val pos = Prefs.position(ctx)
        val row = pos / 3
        val col = pos % 3
        val view = build(menuAbove = row == 2)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        val vertical = when (row) {
            0 -> Gravity.TOP
            1 -> Gravity.CENTER_VERTICAL
            else -> Gravity.BOTTOM
        }
        val horizontal = when (col) {
            0 -> Gravity.LEFT
            1 -> Gravity.CENTER_HORIZONTAL
            else -> Gravity.RIGHT
        }
        lp.gravity = vertical or horizontal
        lp.x = if (col == 1) 0 else dp(Prefs.margin(ctx))
        lp.y = if (row == 1) 0 else dp(Prefs.margin(ctx))

        try {
            wm.addView(view, lp)
            bar = view
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(160).start()
            restartTimer()
        } catch (e: Exception) {
            // "Display over other apps" is not granted
            bar = null
            mainButton = null
            menu = null
            target = null
        }
    }

    /** The popup timed out or was closed with X without a delay being chosen. */
    private fun ignore() {
        val uri = target
        val wasWaiting = bar != null && !chosen
        dismiss()
        if (wasWaiting && uri != null && Prefs.deleteIfIgnored(ctx)) {
            DeleteWorker.schedule(ctx, uri, Prefs.defaultMinutes(ctx))
        }
    }

    /** Removes the popup from the screen, nothing else happens. */
    fun dismiss() {
        ui.removeCallbacks(onTimeout)
        ui.removeCallbacks(onFinished)
        bar?.let {
            try {
                wm.removeView(it)
            } catch (e: Exception) {
                // already gone
            }
        }
        bar = null
        mainButton = null
        menu = null
        target = null
    }

    private fun choose(minutes: Int) {
        if (chosen) return
        chosen = true
        target?.let { DeleteWorker.schedule(ctx, it, minutes) }
        ui.removeCallbacks(onTimeout)
        menu?.visibility = View.GONE
        mainButton?.text = "✓ " + deleteLabel(minutes)
        ui.postDelayed(onFinished, 1200)
    }

    private fun restartTimer() {
        ui.removeCallbacks(onTimeout)
        ui.postDelayed(onTimeout, Prefs.popupSeconds(ctx) * 1000L)
    }

    private fun build(menuAbove: Boolean): View {
        val container = object : LinearLayout(ctx) {
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (!chosen) restartTimer()      // every touch gives a fresh countdown
                return super.dispatchTouchEvent(ev)
            }
        }
        container.orientation = LinearLayout.VERTICAL
        container.layoutDirection = View.LAYOUT_DIRECTION_LTR    // dots stay left, X stays right

        // list of delays, hidden until the three dots are tapped
        val list = LinearLayout(ctx)
        list.orientation = LinearLayout.VERTICAL
        for (minutes in DURATION_CHOICES) {
            val item = TextView(ctx)
            item.text = durationLabel(minutes)
            item.setTextColor(Color.WHITE)
            item.textSize = 15f
            item.gravity = Gravity.CENTER
            item.setPadding(dp(16), dp(11), dp(16), dp(11))
            item.setOnClickListener { choose(minutes) }
            list.addView(item, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        val menuView = ScrollView(ctx)
        menuView.addView(list)
        menuView.background = rounded(PANEL, 20)
        menuView.visibility = View.GONE

        // the bar itself:  [dots]  [delete after N]  [X]
        val more = icon(R.drawable.ic_more, "گزینه‌های زمان")
        val close = icon(R.drawable.ic_close, "بستن")
        val main = TextView(ctx)
        main.text = deleteLabel(Prefs.defaultMinutes(ctx))
        main.setTextColor(Color.WHITE)
        main.textSize = 14f
        main.setTypeface(main.typeface, Typeface.BOLD)
        main.gravity = Gravity.CENTER
        main.setPadding(dp(16), 0, dp(16), 0)
        main.background = rounded(ACCENT, 20)

        main.setOnClickListener { choose(Prefs.defaultMinutes(ctx)) }
        more.setOnClickListener {
            menuView.visibility = if (menuView.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        close.setOnClickListener { ignore() }

        val pill = LinearLayout(ctx)
        pill.orientation = LinearLayout.HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.setPadding(dp(4), dp(4), dp(4), dp(4))
        pill.background = rounded(PANEL, 28)
        pill.addView(more)
        val mainLp = LinearLayout.LayoutParams(WRAP, dp(40))
        mainLp.setMargins(dp(4), 0, dp(4), 0)
        pill.addView(main, mainLp)
        pill.addView(close)

        val pillLp = LinearLayout.LayoutParams(WRAP, WRAP)
        pillLp.gravity = Gravity.CENTER_HORIZONTAL
        val menuLp = LinearLayout.LayoutParams(MATCH, dp(200))
        if (menuAbove) {
            // popup sits near the bottom: the list opens upwards
            menuLp.bottomMargin = dp(6)
            container.addView(menuView, menuLp)
            container.addView(pill, pillLp)
        } else {
            menuLp.topMargin = dp(6)
            container.addView(pill, pillLp)
            container.addView(menuView, menuLp)
        }

        mainButton = main
        menu = menuView
        return container
    }

    private fun icon(res: Int, description: String): ImageView {
        val v = ImageView(ctx)
        v.setImageResource(res)
        v.contentDescription = description
        v.scaleType = ImageView.ScaleType.CENTER_INSIDE
        v.setPadding(dp(10), dp(10), dp(10), dp(10))
        v.layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        return v
    }

    private fun rounded(color: Int, radiusDp: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radiusDp).toFloat()
        return d
    }

    private fun dp(v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        val PANEL = Color.parseColor("#F2202124")
        val ACCENT = Color.parseColor("#3B82F6")
    }
}

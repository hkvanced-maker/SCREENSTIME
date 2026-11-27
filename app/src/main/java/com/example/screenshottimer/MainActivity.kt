package com.example.screenshottimer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Single settings screen: on/off, permissions, popup placement, timings, delay list. */
class MainActivity : Activity() {

    private class Perm(val title: String, val ok: Boolean, val grant: () -> Unit)

    private lateinit var permsBox: LinearLayout
    private lateinit var chips: FlowLayout
    private var testPopup: Popup? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val master = Switch(this)
        master.text = "فعال‌سازی"
        master.textSize = 17f
        master.isChecked = Prefs.enabled(this)
        master.setOnCheckedChangeListener { _, on ->
            if (on && !requiredOk()) {
                master.isChecked = false
                toast("اول مجوزهای اصلی رو بده (سه مورد اول)")
            } else {
                Prefs.setEnabled(this, on)
                if (on) ScreenshotService.start(this) else ScreenshotService.stop(this)
            }
        }

        permsBox = LinearLayout(this)
        permsBox.orientation = LinearLayout.VERTICAL

        val ignoreSwitch = Switch(this)
        ignoreSwitch.text = "اگه به پاپ‌آپ دست نزنم یا ✕ بزنم، با همون زمان پیش‌فرض حذف بشه"
        ignoreSwitch.textSize = 14f
        ignoreSwitch.isChecked = Prefs.deleteIfIgnored(this)
        ignoreSwitch.setOnCheckedChangeListener { _, on -> Prefs.setDeleteIfIgnored(this, on) }

        val testButton = Button(this)
        testButton.text = "نمایش پاپ‌آپ آزمایشی"
        testButton.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                testPopup?.dismiss()
                testPopup = Popup(applicationContext).also { it.show(null) }
            } else {
                toast("اول مجوز «نمایش روی سایر برنامه‌ها» رو بده")
            }
        }

        chips = FlowLayout(this)
        refreshChips()

        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(16), dp(16), dp(16), dp(32))
        page.addView(label("حذف خودکار اسکرین‌شات", 22f, INK, true))
        val hint = label("بعد از هر اسکرین‌شات یه نوار کوچیک میاد و می‌پرسه کی حذفش کنم.", 13f, MUTED)
        hint.setPadding(0, dp(4), 0, dp(14))
        page.addView(hint)
        page.addView(card("", master))
        page.addView(card("مجوزها (سه مورد اول لازمه)", permsBox))
        page.addView(card("جای نمایش پاپ‌آپ", placementPicker()))
        page.addView(
            card(
                "زمان‌ها",
                slider("مدت نمایش پاپ‌آپ", 2, 30, Prefs.popupSeconds(this), { faNum(it) + " ثانیه" }) {
                    Prefs.setPopupSeconds(this, it)
                },
                minutesInput(),
                ignoreSwitch
            )
        )
        page.addView(card("لیست زمان‌ها (پشت ⋯)", *durationEditor()))
        page.addView(testButton)

        val scroll = ScrollView(this)
        scroll.layoutDirection = View.LAYOUT_DIRECTION_RTL
        scroll.setBackgroundColor(BG)
        scroll.clipToPadding = false
        scroll.addView(page)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        // revives the watcher if the system killed it while the app was closed
        if (Prefs.enabled(this) && requiredOk()) ScreenshotService.start(this)
    }

    override fun onDestroy() {
        testPopup?.dismiss()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- permissions

    private fun mediaPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
        else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun hasMedia(): Boolean =
        checkSelfPermission(mediaPermission()) == PackageManager.PERMISSION_GRANTED

    private fun requiredOk(): Boolean =
        Settings.canDrawOverlays(this) && hasMedia() && Environment.isExternalStorageManager()

    private fun permissionList(): List<Perm> {
        val list = ArrayList<Perm>()
        list.add(Perm("نمایش روی سایر برنامه‌ها (برای پاپ‌آپ)", Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        list.add(Perm("دسترسی به عکس‌ها (تشخیص اسکرین‌شات)", hasMedia()) {
            requestPermissions(arrayOf(mediaPermission()), 1)
        })
        list.add(Perm("دسترسی به همه فایل‌ها (برای حذف)", Environment.isExternalStorageManager()) {
            startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            )
        })
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            list.add(Perm("اعلان‌ها (پیشنهادی)", granted) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
            })
        }
        val power = getSystemService(PowerManager::class.java)
        list.add(Perm("بدون محدودیت باتری (پیشنهادی)", power.isIgnoringBatteryOptimizations(packageName)) {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        })
        return list
    }

    private fun refreshPermissions() {
        permsBox.removeAllViews()
        for (p in permissionList()) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(4), 0, dp(4))

            val mark = label(if (p.ok) "✓" else "✕", 18f, if (p.ok) GREEN else RED, true)
            mark.setPadding(0, 0, dp(10), 0)
            row.addView(mark)
            row.addView(label(p.title, 14f, INK), LinearLayout.LayoutParams(0, WRAP, 1f))
            if (!p.ok) {
                val btn = Button(this)
                btn.text = "اعطا"
                btn.setOnClickListener { p.grant() }
                row.addView(btn)
            }
            permsBox.addView(row)
        }
    }

    // ---------------------------------------------------------------- placement

    /** A phone-shaped box: touch or drag anywhere to choose where the popup appears. */
    private fun placementPicker(): View {
        val bounds = windowManager.maximumWindowMetrics.bounds
        val shortSide = minOf(bounds.width(), bounds.height()).toFloat()
        val longSide = maxOf(bounds.width(), bounds.height()).toFloat()
        val pw = dp(220)
        val ph = (pw * longSide / shortSide).toInt()
        val scale = pw / shortSide
        val density = resources.displayMetrics.density
        val mockW = (200 * density * scale).toInt().coerceAtLeast(dp(40))     // real bar is ~200dp wide
        val mockH = (52 * density * scale).toInt().coerceAtLeast(dp(16))

        val mock = TextView(this)
        mock.text = "⋯   ${shortLabel(Prefs.defaultMinutes(this))}   ✕"
        mock.textSize = 10f
        mock.setTextColor(Color.WHITE)
        mock.gravity = Gravity.CENTER
        mock.layoutDirection = View.LAYOUT_DIRECTION_LTR
        mock.background = rounded(Color.parseColor("#202124"), 14)

        fun place(fx: Float, fy: Float) {
            mock.translationX = (fx * pw - mockW / 2f).coerceIn(0f, (pw - mockW).toFloat())
            mock.translationY = (fy * ph - mockH / 2f).coerceIn(0f, (ph - mockH).toFloat())
        }

        val frame = FrameLayout(this)
        frame.layoutDirection = View.LAYOUT_DIRECTION_LTR
        frame.background = rounded(Color.parseColor("#D1D5DB"), 22)
        frame.addView(mock, FrameLayout.LayoutParams(mockW, mockH))
        val frameLp = LinearLayout.LayoutParams(pw, ph)
        frameLp.gravity = Gravity.CENTER_HORIZONTAL
        frameLp.topMargin = dp(6)
        frame.layoutParams = frameLp
        place(Prefs.posX(this), Prefs.posY(this))

        frame.setOnTouchListener { v, e ->
            v.parent.requestDisallowInterceptTouchEvent(true)     // don't scroll the page while dragging
            val fx = (e.x / pw).coerceIn(0f, 1f)
            val fy = (e.y / ph).coerceIn(0f, 1f)
            place(fx, fy)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                Prefs.setPos(this, fx, fy)
            }
            true
        }
        return frame
    }

    // ---------------------------------------------------------------- settings widgets

    private fun slider(
        title: String, lo: Int, hi: Int, value: Int,
        fmt: (Int) -> String, save: (Int) -> Unit
    ): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(10), 0, dp(4))

        val shown = label(fmt(value), 14f, PRIMARY, true)
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.addView(label(title, 14f, INK), LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(shown)

        val seek = SeekBar(this)
        seek.max = hi - lo
        seek.progress = value - lo
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                shown.text = fmt(progress + lo)
                if (fromUser) save(progress + lo)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        box.addView(head)
        box.addView(seek)
        return box
    }

    /** Default delay shown on the middle button: "45", "45m", "2h", "3d". */
    private fun minutesInput(): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(10), 0, dp(6))

        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.setSingleLine()
        input.gravity = Gravity.CENTER
        input.setText(shortLabel(Prefs.defaultMinutes(this)))
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val v = parseDuration(s?.toString() ?: "")
                if (v != null) Prefs.setDefaultMinutes(this@MainActivity, v)
            }
        })

        row.addView(label("زمان پیش‌فرض دکمه‌ی وسط (مثلا 45m یا 2h)", 14f, INK), LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(input, LinearLayout.LayoutParams(dp(90), WRAP))
        return row
    }

    /** Which delays appear behind the dots + how they are written. */
    private fun durationEditor(): Array<View> {
        val style = segmented("45m", "۴۵ دقیقه", if (Prefs.shortLabels(this)) 0 else 1) {
            Prefs.setShortLabels(this, it == 0)
            refreshChips()
        }
        val styleTitle = label("شکل نوشتن زمان‌ها", 14f, INK)
        styleTitle.setPadding(0, 0, 0, dp(6))

        val tapHint = label("روی هر زمان بزنی حذف میشه.", 12f, MUTED)
        tapHint.setPadding(0, dp(14), 0, dp(6))

        val input = EditText(this)
        input.hint = "مثلا 90m یا 2h یا 3d"
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.setSingleLine()
        val add = Button(this)
        add.text = "افزودن"
        add.setOnClickListener {
            val v = parseDuration(input.text.toString())
            val cur = Prefs.durations(this)
            if (v == null) {
                toast("فرمت درست نیست. مثال: 90m ، 2h ، 3d")
            } else if (cur.size >= 30) {
                toast("حداکثر ۳۰ زمان")
            } else {
                Prefs.setDurations(this, cur + v)
                input.setText("")
                refreshChips()
            }
        }
        val addRow = LinearLayout(this)
        addRow.orientation = LinearLayout.HORIZONTAL
        addRow.gravity = Gravity.CENTER_VERTICAL
        addRow.setPadding(0, dp(10), 0, 0)
        addRow.addView(input, LinearLayout.LayoutParams(0, WRAP, 1f))
        addRow.addView(add)

        val reset = Button(this)
        reset.text = "بازنشانی لیست"
        reset.setOnClickListener {
            Prefs.setDurations(this, DEFAULT_DURATIONS)
            refreshChips()
        }

        return arrayOf(styleTitle, style, tapHint, chips, addRow, reset)
    }

    private fun refreshChips() {
        chips.removeAllViews()
        for (m in Prefs.durations(this)) {
            val chip = label(durationLabel(this, m) + "  ✕", 14f, INK)
            chip.setPadding(dp(12), dp(7), dp(12), dp(7))
            chip.background = rounded(Color.parseColor("#E5E7EB"), 16)
            chip.setOnClickListener {
                val cur = Prefs.durations(this)
                if (cur.size > 1) {
                    Prefs.setDurations(this, cur - m)
                    refreshChips()
                } else {
                    toast("حداقل یه زمان باید بمونه")
                }
            }
            chips.addView(chip)
        }
    }

    /** Two-option toggle button. */
    private fun segmented(a: String, b: String, selected: Int, pick: (Int) -> Unit): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.layoutDirection = View.LAYOUT_DIRECTION_LTR
        row.background = rounded(Color.parseColor("#E5E7EB"), 14)
        row.setPadding(dp(3), dp(3), dp(3), dp(3))

        val tabs = ArrayList<TextView>()
        fun paint(sel: Int) {
            tabs.forEachIndexed { i, t ->
                t.setTextColor(if (i == sel) Color.WHITE else INK)
                t.background = rounded(if (i == sel) PRIMARY else Color.TRANSPARENT, 11)
            }
        }
        for ((i, text) in listOf(a, b).withIndex()) {
            val t = label(text, 14f, INK, true)
            t.gravity = Gravity.CENTER
            t.setPadding(0, dp(9), 0, dp(9))
            t.setOnClickListener {
                paint(i)
                pick(i)
            }
            tabs.add(t)
            row.addView(t, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        paint(selected)
        return row
    }

    // ---------------------------------------------------------------- small helpers

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun rounded(color: Int, radiusDp: Int): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.cornerRadius = dp(radiusDp).toFloat()
        return d
    }

    private fun label(s: String, size: Float = 15f, color: Int = INK, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.setTypeface(t.typeface, Typeface.BOLD)
        return t
    }

    private fun card(title: String, vararg items: View): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = rounded(Color.WHITE, 16)
        c.setPadding(dp(16), dp(14), dp(16), dp(14))
        if (title.isNotEmpty()) {
            val t = label(title, 15f, INK, true)
            t.setPadding(0, 0, 0, dp(8))
            c.addView(t)
        }
        for (item in items) c.addView(item)
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.bottomMargin = dp(12)
        c.layoutParams = lp
        return c
    }

    private companion object {
        val BG = Color.parseColor("#F4F5F7")
        val INK = Color.parseColor("#111827")
        val MUTED = Color.parseColor("#6B7280")
        val PRIMARY = Color.parseColor("#3B82F6")
        val GREEN = Color.parseColor("#16A34A")
        val RED = Color.parseColor("#DC2626")
    }
}

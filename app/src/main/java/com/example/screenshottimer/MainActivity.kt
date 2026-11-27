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
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Single settings screen: on/off, permissions, popup position, timings. */
class MainActivity : Activity() {

    private class Perm(val title: String, val ok: Boolean, val grant: () -> Unit)

    private val cells = ArrayList<TextView>()
    private lateinit var permsBox: LinearLayout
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

        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(16), dp(16), dp(16), dp(32))
        page.addView(label("حذف خودکار اسکرین‌شات", 22f, INK, true))
        val hint = label("بعد از هر اسکرین‌شات یه نوار کوچیک میاد و می‌پرسه کی حذفش کنم.", 13f, MUTED)
        hint.setPadding(0, dp(4), 0, dp(14))
        page.addView(hint)
        page.addView(card("", master))
        page.addView(card("مجوزها (سه مورد اول لازمه)", permsBox))
        page.addView(
            card(
                "جای نمایش پاپ‌آپ",
                positionPicker(),
                slider("فاصله از لبه", 0, 160, Prefs.margin(this), { faNum(it) }) { Prefs.setMargin(this, it) }
            )
        )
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

    // ---------------------------------------------------------------- settings widgets

    /** 3x3 grid that looks like the screen; tap a cell to choose where the popup appears. */
    private fun positionPicker(): View {
        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        grid.layoutDirection = View.LAYOUT_DIRECTION_LTR          // left stays left
        grid.background = rounded(Color.parseColor("#E5E7EB"), 14)
        grid.setPadding(dp(4), dp(4), dp(4), dp(4))
        val gridLp = LinearLayout.LayoutParams(WRAP, WRAP)
        gridLp.gravity = Gravity.CENTER_HORIZONTAL
        grid.layoutParams = gridLp

        cells.clear()
        for (r in 0..2) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (c in 0..2) {
                val index = r * 3 + c
                val cell = TextView(this)
                cell.gravity = Gravity.CENTER
                cell.textSize = 18f
                cell.setOnClickListener {
                    Prefs.setPosition(this, index)
                    paintCells()
                }
                cells.add(cell)
                val lp = LinearLayout.LayoutParams(dp(64), dp(52))
                lp.setMargins(dp(3), dp(3), dp(3), dp(3))
                row.addView(cell, lp)
            }
            grid.addView(row)
        }
        paintCells()
        return grid
    }

    private fun paintCells() {
        val selected = Prefs.position(this)
        cells.forEachIndexed { i, cell ->
            cell.text = if (i == selected) "●" else ""
            cell.setTextColor(Color.WHITE)
            cell.background = rounded(if (i == selected) PRIMARY else Color.WHITE, 10)
        }
    }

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

    /** Default delay shown on the middle button of the popup. */
    private fun minutesInput(): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(10), 0, dp(6))

        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.gravity = Gravity.CENTER
        input.setText(Prefs.defaultMinutes(this).toString())
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val v = s?.toString()?.toIntOrNull()
                if (v != null && v in 1..525600) Prefs.setDefaultMinutes(this@MainActivity, v)
            }
        })

        row.addView(label("زمان پیش‌فرض دکمه‌ی وسط (دقیقه)", 14f, INK), LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(input, LinearLayout.LayoutParams(dp(90), WRAP))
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

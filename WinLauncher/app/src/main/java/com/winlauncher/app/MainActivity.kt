package com.winlauncher.app

import android.Manifest
import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    private lateinit var workArea: FrameLayout
    private lateinit var grid: GridLayout
    private lateinit var windowLayer: FrameLayout
    private lateinit var barCenter: LinearLayout
    private lateinit var statusView: TextView
    private lateinit var clockView: TextView

    private val overlays = mutableListOf<View>()
    private val windows = mutableListOf<FloatWindow>()
    private var allApps: List<AppItem> = emptyList()
    private var cascade = 0
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { updateClock(); handler.postDelayed(this, 15000) }
    }

    // ---------------------------------------------------------------- lifecycle
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        loadApps()
        buildUi()
        if (Build.VERSION.SDK_INT >= 31) requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
    }

    override fun onResume() {
        super.onResume()
        loadApps()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (overlays.isNotEmpty()) closePanels() // launcher: tombol back tidak keluar
    }

    // ---------------------------------------------------------------- data
    private fun loadApps() {
        val pm = packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        allApps = pm.queryIntentActivities(q, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { AppItem(it.activityInfo.packageName, it.loadLabel(pm).toString(), it.loadIcon(pm)) }
            .distinctBy { it.id }
            .sortedBy { it.label.lowercase() }
    }

    private fun appById(id: String): AppItem? =
        Builtins.ITEMS.firstOrNull { it.id == id } ?: allApps.firstOrNull { it.id == id }

    // ---------------------------------------------------------------- UI utama
    private fun buildUi() {
        root = FrameLayout(this)
        root.background = wallpaperDrawable(Prefs.wallpaper)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        workArea = FrameLayout(this)
        grid = GridLayout(this).apply {
            orientation = GridLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        windowLayer = FrameLayout(this)
        workArea.addView(grid, FrameLayout.LayoutParams(MATCH, MATCH))
        workArea.addView(windowLayer, FrameLayout.LayoutParams(MATCH, MATCH))
        col.addView(workArea, LinearLayout.LayoutParams(MATCH, 0, 1f))
        col.addView(buildTaskbar(), LinearLayout.LayoutParams(MATCH, dp(48)))
        root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)
        workArea.post { fillDesktop() }
    }

    fun applySettings() {
        root.background = wallpaperDrawable(Prefs.wallpaper)
        (barCenter.layoutParams as FrameLayout.LayoutParams).gravity = centerGravity()
        barCenter.requestLayout()
        fillDesktop()
        refreshTaskbar()
    }

    // ---------------------------------------------------------------- desktop
    private fun fillDesktop() {
        grid.removeAllViews()
        val size = Prefs.iconDp
        val cellW = dp(size + 28)
        val cellH = dp(size + 44)
        grid.rowCount = max(1, (workArea.height - dp(16)) / cellH)
        for (id in Prefs.pinned) {
            val item = appById(id) ?: continue
            grid.addView(desktopCell(item, size), GridLayout.LayoutParams().apply { width = cellW; height = cellH })
        }
    }

    private fun iconView(item: AppItem, px: Int): View =
        if (item.icon != null) ImageView(this).apply {
            setImageDrawable(item.icon)
            layoutParams = LinearLayout.LayoutParams(px, px)
        } else TextView(this).apply {
            text = item.glyph
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px * 0.5f)
            gravity = Gravity.CENTER
            background = rounded(item.color, dp(10).toFloat())
            layoutParams = LinearLayout.LayoutParams(px, px)
        }

    private fun desktopCell(item: AppItem, size: Int): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(4), dp(6), dp(4), dp(2))
        addView(iconView(item, dp(size)))
        addView(text(item.label, 11f).apply {
            maxLines = 2; gravity = Gravity.CENTER
            ellipsize = android.text.TextUtils.TruncateAt.END
            setShadowLayer(4f, 1f, 1f, Color.BLACK)
        }, LinearLayout.LayoutParams(MATCH, WRAP))
        setOnClickListener { openApp(item) }
        setOnLongClickListener { itemMenu(this, item); true }
    }

    private fun itemMenu(anchor: View, item: AppItem) {
        val m = PopupMenu(this, anchor)
        m.menu.add(0, 1, 0, "Buka")
        if (!item.id.startsWith("builtin:")) m.menu.add(0, 2, 0, "Buka layar penuh")
        val pinned = Prefs.pinned.contains(item.id)
        m.menu.add(0, 3, 0, if (pinned) "Lepas dari desktop" else "Pin ke desktop")
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> openApp(item)
                2 -> openApp(item, forceFull = true)
                3 -> { Prefs.pinned = if (pinned) Prefs.pinned - item.id else Prefs.pinned + item.id; fillDesktop() }
            }
            true
        }
        m.show()
    }

    // ---------------------------------------------------------------- membuka aplikasi
    fun openApp(item: AppItem, forceFull: Boolean = false) {
        closePanels()
        when (item.id) {
            "builtin:browser" -> openWindow(item.id, item.label, item.glyph ?: "", 0.7f, 0.8f) { Builtins.browser(this, null) }
            "builtin:settings" -> openWindow(item.id, item.label, item.glyph ?: "", 0.5f, 0.8f) { Builtins.settings(this) }
            "builtin:notes" -> openWindow(item.id, item.label, item.glyph ?: "", 0.4f, 0.7f) { Builtins.notes(this) }
            "builtin:calc" -> openWindow(item.id, item.label, item.glyph ?: "", 0.3f, 0.85f) { Builtins.calc(this) }
            else -> launchExternal(item.id, Prefs.floating && !forceFull)
        }
    }

    /** Buka aplikasi HP (Chrome, WhatsApp, dst) sebagai jendela freeform dengan ukuran tertentu. */
    private fun launchExternal(pkg: String, floating: Boolean) {
        val i = packageManager.getLaunchIntentForPackage(pkg) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opts = ActivityOptions.makeBasic()
        if (floating) {
            val dm = resources.displayMetrics
            val w = (dm.widthPixels * 0.6).toInt()
            val h = (dm.heightPixels * 0.7).toInt()
            val off = dp(28) * (cascade++ % 5)
            val l = (dm.widthPixels - w) / 2 + off
            val t = dp(24) + off
            opts.setLaunchBounds(Rect(l, t, l + w, t + h))
        }
        try { startActivity(i, opts.toBundle()) }
        catch (e: Exception) { Toast.makeText(this, "Gagal membuka aplikasi", Toast.LENGTH_SHORT).show() }
    }

    private fun openWindow(key: String, title: String, glyph: String, wf: Float, hf: Float, build: () -> View) {
        windows.firstOrNull { it.key == key }?.let {
            if (it.isMinimized) it.restoreOrFocus() else it.bringToFront()
            refreshTaskbar(); return
        }
        val w = (workArea.width * wf).toInt()
        val h = (workArea.height * hf).toInt()
        val win = FloatWindow(this, key, title, glyph, build(), w, h)
        windowLayer.addView(win)
        val off = dp(24) * (cascade++ % 6)
        win.x = (workArea.width - w) / 2f + off
        win.y = dp(8) + off.toFloat()
        windows += win
        refreshTaskbar()
    }

    fun closeWindow(win: FloatWindow) {
        windowLayer.removeView(win)
        windows.remove(win)
        refreshTaskbar()
    }

    fun openNotifications() {
        val s = WinAccessibilityService.instance
        if (s != null) s.openNotifications()
        else Toast.makeText(this, "Aktifkan Layanan Aksesibilitas dulu (Pengaturan)", Toast.LENGTH_LONG).show()
    }

    // ---------------------------------------------------------------- taskbar
    private fun centerGravity() = if (Prefs.taskbarCenter) Gravity.CENTER_HORIZONTAL else Gravity.START

    private fun buildTaskbar(): View {
        val bar = FrameLayout(this).apply { setBackgroundColor(0xEE1C1C24.toInt()) }
        barCenter = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        bar.addView(barCenter, FrameLayout.LayoutParams(WRAP, MATCH, centerGravity()))

        val tray = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        statusView = text("📶 🔊 🔋", 12f).apply {
            gravity = Gravity.CENTER; setPadding(dp(8), 0, dp(8), 0); setOnClickListener { toggleQuick() }
        }
        clockView = text("", 11f).apply {
            gravity = Gravity.END; setPadding(dp(8), 0, dp(8), 0); setOnClickListener { toggleQuick() }
        }
        val bell = text("🔔", 16f).apply {
            gravity = Gravity.CENTER; setPadding(dp(8), 0, dp(10), 0); setOnClickListener { openNotifications() }
        }
        tray.addView(statusView, LinearLayout.LayoutParams(WRAP, MATCH))
        tray.addView(clockView, LinearLayout.LayoutParams(WRAP, MATCH))
        tray.addView(bell, LinearLayout.LayoutParams(WRAP, MATCH))
        bar.addView(tray, FrameLayout.LayoutParams(WRAP, MATCH, Gravity.END))

        refreshTaskbar()
        updateClock()
        return bar
    }

    fun refreshTaskbar() {
        barCenter.removeAllViews()
        barCenter.addView(startButton(), LinearLayout.LayoutParams(dp(44), MATCH))
        barCenter.addView(searchPill(), LinearLayout.LayoutParams(dp(170), dp(34)).apply { setMargins(dp(4), 0, dp(8), 0) })

        val shown = HashSet<String>()
        for (id in listOf("builtin:browser", "builtin:settings", "com.android.chrome", "com.whatsapp")) {
            val item = appById(id) ?: continue
            shown += id
            barCenter.addView(taskbarButton(item, id))
        }
        for (w in windows) {
            if (w.key in shown) continue
            barCenter.addView(taskbarButton(AppItem(w.key, w.title, null, w.glyph, 0xFF3A3A44.toInt()), w.key))
        }
    }

    private fun taskbarButton(item: AppItem, key: String): View {
        val win = windows.firstOrNull { it.key == key }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            if (win != null && !win.isMinimized) background = rounded(0x33FFFFFF, dp(6).toFloat())
            addView(iconView(item, dp(26)))
            addView(View(this@MainActivity).apply {
                background = rounded(if (win != null) 0xFF4CC2FF.toInt() else Color.TRANSPARENT, dp(2).toFloat())
            }, LinearLayout.LayoutParams(dp(14), dp(3)).apply { topMargin = dp(2) })
            setOnClickListener {
                val w = windows.firstOrNull { it.key == key }
                if (w != null) w.restoreOrFocus() else openApp(item)
            }
        }.also { it.layoutParams = LinearLayout.LayoutParams(dp(44), MATCH).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) } }
    }

    private fun startButton(): View = object : View(this) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4CC2FF.toInt() }
        override fun onDraw(c: Canvas) {
            val s = width * 0.28f
            val g = width * 0.04f
            val x0 = (width - 2 * s - g) / 2
            val y0 = (height - 2 * s - g) / 2
            for (i in 0..1) for (j in 0..1) {
                val l = x0 + i * (s + g)
                val t = y0 + j * (s + g)
                c.drawRect(l, t, l + s, t + s, p)
            }
        }
    }.apply { setOnClickListener { toggleStart() } }

    private fun searchPill(): View = text("🔍  Cari", 13f, 0xCCFFFFFF.toInt()).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), 0, dp(14), 0)
        background = rounded(0x33FFFFFF, dp(17).toFloat())
        setOnClickListener { if (overlays.isNotEmpty()) closePanels() else showSearch() }
    }

    private fun updateClock() {
        clockView.text = SimpleDateFormat("HH:mm\ndd-MM-yyyy", Locale.getDefault()).format(Date())
        val bi = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val pct = bi?.let {
            it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / max(1, it.getIntExtra(BatteryManager.EXTRA_SCALE, 100))
        } ?: 0
        statusView.text = "📶 🔊 🔋$pct%"
    }

    // ---------------------------------------------------------------- panel (Start, Search, Quick Settings)
    private fun showPanel(panel: View, w: Int, h: Int, gravity: Int) {
        closePanels()
        val scrim = View(this).apply { setOnClickListener { closePanels() } }
        root.addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH).apply { bottomMargin = dp(48) })
        root.addView(panel, FrameLayout.LayoutParams(w, h, gravity).apply { setMargins(dp(8), 0, dp(8), dp(56)) })
        overlays += scrim
        overlays += panel
    }

    fun closePanels() {
        overlays.forEach { root.removeView(it) }
        overlays.clear()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(root.windowToken, 0)
    }

    private fun toggleQuick() {
        if (overlays.isNotEmpty()) { closePanels(); return }
        showPanel(QuickSettings.build(this), dp(330), WRAP, Gravity.BOTTOM or Gravity.END)
    }

    private fun toggleStart() {
        if (overlays.isNotEmpty()) { closePanels(); return }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(0xF2202028.toInt(), dp(14).toFloat())
            elevation = dp(16).toFloat()
        }
        panel.addView(text("Semua aplikasi", 13f, 0xFF7FB7FF.toInt()).apply { setPadding(dp(4), 0, 0, dp(8)) })
        val items = Builtins.ITEMS + allApps
        val gv = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dp(6)
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            adapter = object : BaseAdapter() {
                override fun getCount() = items.size
                override fun getItem(p: Int) = items[p]
                override fun getItemId(p: Int) = p.toLong()
                override fun getView(p: Int, cv: View?, parent: ViewGroup?): View = startCell(items[p])
            }
        }
        panel.addView(gv, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val h = min(dp(480), root.height - dp(64))
        val g = if (Prefs.taskbarCenter) Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL else Gravity.BOTTOM or Gravity.START
        showPanel(panel, dp(440), h, g)
    }

    private fun startCell(item: AppItem): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(2), dp(6), dp(2), dp(6))
        addView(iconView(item, dp(40)))
        addView(text(item.label, 11f).apply {
            maxLines = 1; gravity = Gravity.CENTER
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(MATCH, WRAP))
        setOnClickListener { openApp(item) }
        setOnLongClickListener { itemMenu(this, item); true }
    }

    private fun showSearch() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(10))
            background = rounded(0xF2202028.toInt(), dp(14).toFloat())
            elevation = dp(16).toFloat()
        }
        val et = EditText(this).apply {
            hint = "Ketik untuk mencari…"
            setSingleLine(); setTextColor(Color.WHITE); setHintTextColor(0x88FFFFFF.toInt()); textSize = 15f
            background = rounded(0xFF3B3B45.toInt(), dp(18).toFloat())
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        val results = mutableListOf<Pair<String, () -> Unit>>()
        val lv = ListView(this)
        val adapter = object : BaseAdapter() {
            override fun getCount() = results.size
            override fun getItem(p: Int) = results[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, cv: View?, parent: ViewGroup?): View =
                text(results[p].first, 14f).apply {
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    setOnClickListener { results[p].second() }
                }
        }
        lv.adapter = adapter
        et.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {}
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                val q = s.toString().trim()
                results.clear()
                if (q.isNotEmpty()) {
                    (Builtins.ITEMS + allApps).filter { it.label.contains(q, ignoreCase = true) }.take(8)
                        .forEach { item -> results += "${item.glyph ?: "📱"}  ${item.label}" to { openApp(item) } }
                    results += "🌐  Cari di web: $q" to {
                        closePanels()
                        openWindow("builtin:browser:" + System.nanoTime(), "Browser", "🌐", 0.7f, 0.8f) {
                            Builtins.browser(this@MainActivity, q)
                        }
                    }
                }
                adapter.notifyDataSetChanged()
            }
        })
        panel.addView(et, LinearLayout.LayoutParams(MATCH, dp(40)))
        panel.addView(lv, LinearLayout.LayoutParams(MATCH, dp(180)).apply { topMargin = dp(8) })
        val g = if (Prefs.taskbarCenter) Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL else Gravity.BOTTOM or Gravity.START
        showPanel(panel, dp(420), WRAP, g)
        et.post {
            et.requestFocus()
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(et, 0)
        }
    }
}

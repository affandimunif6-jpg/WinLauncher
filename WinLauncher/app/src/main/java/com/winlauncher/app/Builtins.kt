package com.winlauncher.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import kotlin.math.abs
import kotlin.math.floor

/** Aplikasi bawaan: Browser, Catatan, Kalkulator, Pengaturan. */
object Builtins {

    val ITEMS = listOf(
        AppItem("builtin:browser", "Browser", null, "🌐", 0xFF0A74DA.toInt()),
        AppItem("builtin:settings", "Pengaturan", null, "⚙️", 0xFF5B5B66.toInt()),
        AppItem("builtin:notes", "Catatan", null, "📝", 0xFFE0A800.toInt()),
        AppItem("builtin:calc", "Kalkulator", null, "🧮", 0xFF2E7D32.toInt())
    )

    // ---------- Browser ----------
    fun browser(a: Activity, start: String?): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(a).apply {
            setBackgroundColor(0xFF2B2B33.toInt())
            setPadding(a.dp(6), a.dp(4), a.dp(6), a.dp(4))
            gravity = Gravity.CENTER_VERTICAL
        }
        val wv = WebView(a)
        val url = EditText(a).apply {
            setSingleLine(); textSize = 13f; setTextColor(Color.WHITE)
            setHintTextColor(0x88FFFFFF.toInt())
            hint = "Cari atau ketik URL"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            background = rounded(0xFF3B3B45.toInt(), a.dp(16).toFloat())
            setPadding(a.dp(12), 0, a.dp(12), 0)
        }
        fun go(q: String) {
            val t = q.trim()
            if (t.isEmpty()) return
            val u = when {
                t.startsWith("http://") || t.startsWith("https://") -> t
                t.contains(".") && !t.contains(" ") -> "https://$t"
                else -> "https://www.google.com/search?q=" + Uri.encode(t)
            }
            wv.loadUrl(u)
        }
        fun tb(t: String, f: () -> Unit) = a.text(t, 16f).apply {
            gravity = Gravity.CENTER; setOnClickListener { f() }
        }.also { bar.addView(it, LinearLayout.LayoutParams(a.dp(36), a.dp(34))) }

        tb("◀") { if (wv.canGoBack()) wv.goBack() }
        tb("⟳") { wv.reload() }
        bar.addView(url, LinearLayout.LayoutParams(0, a.dp(34), 1f))
        url.setOnEditorActionListener { _, _, _ -> go(url.text.toString()); true }

        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(v: WebView?, u: String?, f: android.graphics.Bitmap?) { url.setText(u) }
        }
        box.addView(bar, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(wv, LinearLayout.LayoutParams(-1, 0, 1f))
        wv.loadUrl(start ?: "https://www.google.com")
        return box
    }

    // ---------- Catatan ----------
    fun notes(a: Activity): View = EditText(a).apply {
        setBackgroundColor(0xFF1E1E24.toInt())
        setTextColor(Color.WHITE); textSize = 15f
        gravity = Gravity.TOP or Gravity.START
        setPadding(a.dp(12), a.dp(10), a.dp(12), a.dp(10))
        hint = "Tulis catatan di sini…"; setHintTextColor(0x66FFFFFF)
        setText(Prefs.note)
        addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { Prefs.note = s.toString() }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })
    }

    // ---------- Kalkulator ----------
    fun calc(a: Activity): View {
        var cur = "0"; var acc: Double? = null; var op: String? = null; var fresh = true
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF1E1E24.toInt()) }
        val disp = a.text("0", 32f).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(a.dp(12), a.dp(8), a.dp(16), a.dp(8)); maxLines = 1
        }
        box.addView(disp, LinearLayout.LayoutParams(-1, 0, 1.2f))

        fun fmt(d: Double): String =
            if (d.isNaN() || d.isInfinite()) "Error"
            else if (d == floor(d) && abs(d) < 1e15) d.toLong().toString() else d.toString()
        fun calcOp(x: Double, y: Double, o: String) = when (o) {
            "+" -> x + y; "−" -> x - y; "×" -> x * y; else -> x / y
        }
        fun press(k: String) {
            if (cur == "Error" && k != "C") return
            when {
                k.length == 1 && k[0].isDigit() -> { cur = if (fresh || cur == "0") k else cur + k; fresh = false }
                k == "." -> { if (fresh) { cur = "0."; fresh = false } else if (!cur.contains(".")) cur += "." }
                k == "C" -> { cur = "0"; acc = null; op = null; fresh = true }
                k == "±" -> cur = fmt(-cur.toDouble())
                k == "%" -> cur = fmt(cur.toDouble() / 100)
                else -> {
                    val v = cur.toDouble()
                    if (acc != null && op != null && !fresh) { acc = calcOp(acc!!, v, op!!); cur = fmt(acc!!) }
                    else if (op == null || !fresh) acc = v
                    op = if (k == "=") null else k
                    fresh = true
                }
            }
            disp.text = cur
        }
        val rows = listOf(
            listOf("C", "±", "%", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"), listOf("0", ".", "=")
        )
        for (r in rows) {
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in r) {
                val isOp = k in listOf("÷", "×", "−", "+", "=")
                val b = a.text(k, 20f).apply {
                    gravity = Gravity.CENTER
                    background = rounded(if (isOp) 0xFF0A74DA.toInt() else 0xFF33333D.toInt(), a.dp(8).toFloat())
                    setOnClickListener { press(k) }
                }
                val w = if (k == "0") 2f else 1f
                row.addView(b, LinearLayout.LayoutParams(0, -1, w).apply { setMargins(a.dp(3), a.dp(3), a.dp(3), a.dp(3)) })
            }
            box.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        return box
    }

    // ---------- Pengaturan ----------
    fun settings(host: MainActivity): View {
        val a = host
        val sv = ScrollView(a).apply { setBackgroundColor(0xFF1E1E24.toInt()) }
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(14)) }
        sv.addView(col)

        fun title(t: String) = col.addView(a.text(t, 13f, 0xFF7FB7FF.toInt()).apply { setPadding(0, a.dp(14), 0, a.dp(6)) })
        fun button(t: String, f: () -> Unit): TextView = a.text(t, 14f).apply {
            setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(10))
            background = rounded(0xFF33333D.toInt(), a.dp(8).toFloat())
            setOnClickListener { f() }
        }
        fun rowOf(vararg v: View) = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            v.forEach { addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { rightMargin = a.dp(8) }) }
        }
        fun startIt(i: Intent) { try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }

        title("Taskbar")
        col.addView(rowOf(
            button("Tengah") { Prefs.taskbarCenter = true; host.applySettings() },
            button("Kiri") { Prefs.taskbarCenter = false; host.applySettings() }
        ))

        title("Wallpaper")
        val sw = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        WALLPAPERS.indices.forEach { i ->
            sw.addView(View(a).apply {
                background = wallpaperDrawable(i).apply { cornerRadius = a.dp(8).toFloat() }
                setOnClickListener { Prefs.wallpaper = i; host.applySettings() }
            }, LinearLayout.LayoutParams(a.dp(64), a.dp(40)).apply { rightMargin = a.dp(8) })
        }
        col.addView(sw)

        title("Ukuran ikon desktop")
        col.addView(SeekBar(a).apply {
            max = 50; progress = Prefs.iconDp - 40
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {}
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { Prefs.iconDp = progress + 40; host.applySettings() }
            })
        })

        title("Aplikasi HP")
        col.addView(Switch(a).apply {
            text = "Buka aplikasi sebagai jendela melayang"; setTextColor(Color.WHITE)
            isChecked = Prefs.floating
            setOnCheckedChangeListener { _, c -> Prefs.floating = c }
        })

        title("Izin dan sistem")
        listOf(
            button("Aktifkan Layanan Aksesibilitas (Wi-Fi/Bluetooth)") { startIt(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            button("Izinkan ubah kecerahan dan rotasi") {
                startIt(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.packageName)))
            },
            button("Jadikan WinLauncher launcher utama") { startIt(Intent(Settings.ACTION_HOME_SETTINGS)) },
            button("Buka Pengaturan HP") { startIt(Intent(Settings.ACTION_SETTINGS)) }
        ).forEach { col.addView(it, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = a.dp(8) }) }
        return sv
    }
}

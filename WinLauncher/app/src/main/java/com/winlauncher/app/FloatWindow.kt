package com.winlauncher.app

import android.graphics.Color
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Jendela mengambang ala Windows 11: bar judul bisa digeser, tombol minimize/maximize/close, pojok kanan bawah untuk resize. */
class FloatWindow(
    private val host: MainActivity,
    val key: String,
    val title: String,
    val glyph: String,
    content: View,
    wPx: Int,
    hPx: Int
) : FrameLayout(host) {

    private var maximized = false
    private var px = 0f
    private var py = 0f
    private var pw = 0
    private var ph = 0
    val isMinimized get() = visibility == View.GONE

    init {
        val d = { v: Int -> host.dp(v) }
        background = rounded(0xFF1E1E24.toInt(), d(10).toFloat())
        elevation = d(14).toFloat()
        clipToOutline = true
        layoutParams = LayoutParams(wPx, hPx)

        val col = LinearLayout(host).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(host).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF2B2B33.toInt())
        }
        bar.addView(host.text("  $glyph  $title", 13f).apply { maxLines = 1 },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        fun btn(t: String, onClick: () -> Unit) = host.text(t, 15f).apply {
            gravity = Gravity.CENTER
            setOnClickListener { onClick() }
        }.also { bar.addView(it, LinearLayout.LayoutParams(d(44), d(36))) }

        btn("—") { minimize() }
        btn("▢") { toggleMaximize() }
        btn("✕") { host.closeWindow(this) }

        col.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d(36)))
        col.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(col, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // geser lewat bar judul
        var dx = 0f
        var dy = 0f
        bar.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dx = x - e.rawX; dy = y - e.rawY; bringToFront(); true }
                MotionEvent.ACTION_MOVE -> {
                    if (!maximized) {
                        val p = parent as View
                        x = (e.rawX + dx).coerceIn(-width * 0.7f, p.width - d(60).toFloat())
                        y = (e.rawY + dy).coerceIn(0f, p.height - d(36).toFloat())
                    }
                    true
                }
                else -> true
            }
        }

        // resize lewat pojok kanan bawah
        var sx = 0f
        var sy = 0f
        var sw = 0
        var sh = 0
        val handle = host.text("◢", 16f, 0x99FFFFFF.toInt()).apply { gravity = Gravity.CENTER }
        addView(handle, LayoutParams(d(30), d(30), Gravity.BOTTOM or Gravity.END))
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; sw = width; sh = height; true }
                MotionEvent.ACTION_MOVE -> {
                    if (!maximized) {
                        val lp = layoutParams
                        lp.width = (sw + e.rawX - sx).toInt().coerceAtLeast(d(260))
                        lp.height = (sh + e.rawY - sy).toInt().coerceAtLeast(d(180))
                        layoutParams = lp
                    }
                    true
                }
                else -> true
            }
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) bringToFront()
        return false
    }

    fun minimize() { visibility = View.GONE; host.refreshTaskbar() }

    fun restoreOrFocus() {
        val p = parent as ViewGroup
        if (isMinimized) { visibility = View.VISIBLE; bringToFront() }
        else if (p.getChildAt(p.childCount - 1) === this) minimize()
        else bringToFront()
        host.refreshTaskbar()
    }

    private fun toggleMaximize() {
        val p = parent as View
        val lp = layoutParams
        if (!maximized) {
            px = x; py = y; pw = width; ph = height
            x = 0f; y = 0f
            lp.width = p.width; lp.height = p.height
        } else {
            x = px; y = py
            lp.width = pw; lp.height = ph
        }
        maximized = !maximized
        layoutParams = lp
    }
}

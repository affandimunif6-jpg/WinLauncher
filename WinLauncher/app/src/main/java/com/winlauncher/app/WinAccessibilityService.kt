package com.winlauncher.app

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Menyalakan/mematikan tile quick settings sistem (Wi-Fi, Bluetooth) secara otomatis:
 * buka panel quick settings, cari tile berdasarkan teks, klik, lalu kembali ke launcher.
 */
class WinAccessibilityService : AccessibilityService() {

    companion object {
        var instance: WinAccessibilityService? = null
        val WIFI = listOf("Wi-Fi", "WiFi", "Internet")
        val BLUETOOTH = listOf("Bluetooth")
    }

    private val handler = Handler(Looper.getMainLooper())
    private var pending: List<String>? = null
    private var tries = 0

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun openNotifications() { performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) }

    fun toggleTile(keywords: List<String>) {
        pending = keywords
        tries = 0
        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        handler.postDelayed({ tryClick() }, 800)
    }

    private fun tryClick() {
        val kw = pending ?: return
        var done = false
        val root = rootInActiveWindow
        if (root != null) {
            loop@ for (k in kw) {
                for (node in root.findAccessibilityNodeInfosByText(k)) {
                    val target = clickableAncestor(node) ?: continue
                    if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { done = true; break@loop }
                }
            }
        }
        if (done) {
            pending = null
            handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_HOME) }, 500)
        } else if (++tries < 6) {
            handler.postDelayed({ tryClick() }, 400)
        } else {
            pending = null
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun clickableAncestor(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = n
        var depth = 0
        while (cur != null && depth < 5) {
            if (cur.isClickable) return cur
            cur = cur.parent
            depth++
        }
        return null
    }
}

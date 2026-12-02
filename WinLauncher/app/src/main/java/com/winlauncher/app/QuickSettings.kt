package com.winlauncher.app

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

/** Panel quick settings di pojok kanan bawah (ala Windows 11). */
object QuickSettings {

    private var torchOn = false

    fun build(a: MainActivity): View {
        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14))
            background = rounded(0xF2202028.toInt(), a.dp(14).toFloat())
            elevation = a.dp(16).toFloat()
        }

        val grid = GridLayout(a).apply { columnCount = 3 }
        fun tile(glyph: String, label: String, active: Boolean, onClick: () -> Unit) {
            val t = a.text("$glyph\n$label", 12f).apply {
                gravity = Gravity.CENTER
                background = rounded(if (active) 0xFF0A74DA.toInt() else 0xFF3A3A44.toInt(), a.dp(10).toFloat())
                setOnClickListener { onClick() }
            }
            grid.addView(t, GridLayout.LayoutParams().apply {
                width = a.dp(96); height = a.dp(64); setMargins(a.dp(4), a.dp(4), a.dp(4), a.dp(4))
            })
        }

        tile("📶", "Wi-Fi", wifiOn(a)) { a.closePanels(); toggleViaAccessibility(a, WinAccessibilityService.WIFI) }
        tile("🔷", "Bluetooth", btOn(a)) { a.closePanels(); toggleViaAccessibility(a, WinAccessibilityService.BLUETOOTH) }
        tile("🔦", "Senter", torchOn) { toggleTorch(a); a.closePanels() }
        tile("🔄", "Rotasi", autoRotate(a)) { toggleRotate(a); a.closePanels() }
        tile("🔔", "Notifikasi", false) { a.closePanels(); a.openNotifications() }
        tile("⚙️", "Pengaturan", false) {
            a.closePanels()
            a.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        col.addView(grid)

        // kecerahan
        col.addView(a.text("☀  Kecerahan", 12f).apply { setPadding(a.dp(4), a.dp(10), 0, 0) })
        col.addView(SeekBar(a).apply {
            max = 255
            progress = try { Settings.System.getInt(a.contentResolver, Settings.System.SCREEN_BRIGHTNESS) } catch (_: Exception) { 128 }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { if (u) setBrightness(a, p) }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        // volume
        val am = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        col.addView(a.text("🔊  Volume", 12f).apply { setPadding(a.dp(4), a.dp(8), 0, 0) })
        col.addView(SeekBar(a).apply {
            max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            progress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    if (u) am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        return col
    }

    // ---------- status ----------
    private fun wifiOn(a: Context) = try {
        (a.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled
    } catch (_: Exception) { false }

    private fun btOn(a: Context) = try {
        a.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    } catch (_: Exception) { false }

    private fun autoRotate(a: Context) =
        Settings.System.getInt(a.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1

    // ---------- aksi ----------
    private fun toggleViaAccessibility(a: MainActivity, kw: List<String>) {
        val svc = WinAccessibilityService.instance
        if (svc == null) {
            Toast.makeText(a, "Aktifkan Layanan Aksesibilitas WinLauncher dulu", Toast.LENGTH_LONG).show()
            a.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else svc.toggleTile(kw)
    }

    private fun needWriteSettings(a: MainActivity): Boolean {
        if (Settings.System.canWrite(a)) return false
        Toast.makeText(a, "Izinkan WinLauncher mengubah pengaturan sistem", Toast.LENGTH_LONG).show()
        a.startActivity(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }

    private fun setBrightness(a: MainActivity, v: Int) {
        if (needWriteSettings(a)) return
        Settings.System.putInt(a.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(a.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v.coerceIn(1, 255))
    }

    private fun toggleRotate(a: MainActivity) {
        if (needWriteSettings(a)) return
        Settings.System.putInt(a.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (autoRotate(a)) 0 else 1)
    }

    private fun toggleTorch(a: MainActivity) {
        try {
            val cm = a.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            torchOn = !torchOn
            cm.setTorchMode(id, torchOn)
        } catch (_: Exception) {
            Toast.makeText(a, "Senter tidak tersedia", Toast.LENGTH_SHORT).show()
        }
    }
}

package com.winlauncher.app

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var sp: SharedPreferences
    fun init(c: Context) { sp = c.getSharedPreferences("winlauncher", Context.MODE_PRIVATE) }

    var taskbarCenter: Boolean
        get() = sp.getBoolean("center", true)
        set(v) { sp.edit().putBoolean("center", v).apply() }

    var iconDp: Int
        get() = sp.getInt("icon", 52)
        set(v) { sp.edit().putInt("icon", v).apply() }

    var wallpaper: Int
        get() = sp.getInt("wall", 0)
        set(v) { sp.edit().putInt("wall", v).apply() }

    /** Buka aplikasi HP sebagai jendela melayang (butuh freeform aktif). */
    var floating: Boolean
        get() = sp.getBoolean("floating", true)
        set(v) { sp.edit().putBoolean("floating", v).apply() }

    var note: String
        get() = sp.getString("note", "") ?: ""
        set(v) { sp.edit().putString("note", v).apply() }

    private const val DEFAULT_PINNED =
        "builtin:browser,builtin:settings,builtin:notes,builtin:calc,com.android.chrome,com.whatsapp"

    var pinned: List<String>
        get() = (sp.getString("pinned", DEFAULT_PINNED) ?: "").split(",").filter { it.isNotBlank() }
        set(v) { sp.edit().putString("pinned", v.joinToString(",")).apply() }
}

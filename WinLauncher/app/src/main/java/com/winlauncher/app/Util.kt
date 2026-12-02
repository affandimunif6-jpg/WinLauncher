package com.winlauncher.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.widget.TextView

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun rounded(color: Int, radius: Float): GradientDrawable =
    GradientDrawable().apply { setColor(color); cornerRadius = radius }

fun Context.text(t: String, size: Float = 14f, color: Int = Color.WHITE): TextView =
    TextView(this).apply { text = t; textSize = size; setTextColor(color) }

/** Satu aplikasi: aplikasi HP (icon != null) atau aplikasi bawaan (glyph + color). */
class AppItem(
    val id: String,
    val label: String,
    val icon: Drawable? = null,
    val glyph: String? = null,
    val color: Int = 0
)

val WALLPAPERS: List<IntArray> = listOf(
    longArrayOf(0xFF020024, 0xFF1A1AFF, 0xFF7A1FA2),
    longArrayOf(0xFF0F2027, 0xFF203A43, 0xFF2C5364),
    longArrayOf(0xFF0B3D2E, 0xFF1D976C, 0xFF000000),
    longArrayOf(0xFF232526, 0xFF414345, 0xFF000000)
).map { arr -> arr.map { it.toInt() }.toIntArray() }

fun wallpaperDrawable(index: Int): GradientDrawable =
    GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        WALLPAPERS[index.coerceIn(0, WALLPAPERS.size - 1)]
    )

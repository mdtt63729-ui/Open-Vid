package com.andromotion.engine

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.andromotion.core.LyricCue

/**
 * Renders Bengali / Devanagari / Latin text using Android's built-in HarfBuzz StaticLayout
 * with golden halo + dark shadow onto a reusable RGBA Bitmap for GPU texture upload.
 */
object IndicTextCache {
    fun renderOverlay(
        width: Int,
        height: Int,
        cues: List<LyricCue>,
        timeMs: Long,
        outBitmap: Bitmap
    ): Boolean {
        val active = cues.filter { timeMs in it.startMs..it.endMs }
        outBitmap.eraseColor(Color.TRANSPARENT)
        if (active.isEmpty()) return false

        val canvas = Canvas(outBitmap)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 232, 168)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            setShadowLayer(width * 0.018f, 0f, 3f, Color.argb(235, 20, 8, 0))
        }
        active.forEach { cue ->
            val dt = (timeMs - cue.startMs).coerceAtLeast(0L) / 220f
            val u = dt.coerceIn(0f, 1f)
            val alpha = (u * 255).toInt().coerceIn(0, 255)
            val scale = 1.24f - 0.24f * (1f - (1f - u) * (1f - u))
            paint.textSize = (width * cue.sizeFrac * scale).coerceAtLeast(18f)
            paint.alpha = alpha
            val maxW = (width * 0.86f).toInt().coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(cue.text, 0, cue.text.length, paint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
            canvas.save()
            val tx = (cue.x * width) - maxW / 2f
            val ty = (cue.y * height) - layout.height / 2f + (1f - u) * height * 0.04f
            canvas.translate(tx, ty)
            layout.draw(canvas)
            canvas.restore()
        }
        return true
    }
}

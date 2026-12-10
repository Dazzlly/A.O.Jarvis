package com.example.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/**
 * Generates compact, aspect-matched rounded surface bitmaps for RemoteViews backgrounds
 * so dynamic theme colors, custom accents, corner radius, borders, and exact 0-100%
 * transparency render identically across Android 7 (API 24) through Android 16 (API 36).
 */
object WidgetSurfaceRenderer {

    fun createRoundedSurfaceBitmap(
        widthDp: Int,
        heightDp: Int,
        fillArgb: Int,
        strokeArgb: Int?,
        cornerRadiusDp: Int,
        strokeWidthDp: Float = 1.25f
    ): Bitmap {
        val safeW = widthDp.coerceIn(48, 560)
        val safeH = heightDp.coerceIn(40, 480)
        // Scale down to keep IPC bitmap tiny (~25-65 KB) while maintaining crisp curves
        val maxDim = 260f
        val scale = (maxDim / maxOf(safeW, safeH).toFloat()).coerceAtMost(1.6f)
        val pxW = (safeW * scale).toInt().coerceIn(48, 280)
        val pxH = (safeH * scale).toInt().coerceIn(40, 280)

        val bitmap = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val strokePx = if (strokeArgb != null) (strokeWidthDp * scale).coerceAtLeast(1.2f) else 0f
        val inset = strokePx / 2f + 0.5f
        val rect = RectF(inset, inset, pxW - inset, pxH - inset)
        val maxRadius = minOf(rect.width(), rect.height()) / 2f
        val radiusPx = (cornerRadiusDp * scale).coerceIn(4f, maxRadius)

        val fillAlpha = (fillArgb ushr 24) and 0xFF
        if (fillAlpha > 0) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = fillArgb
            }
            canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint)
        }

        if (strokeArgb != null && ((strokeArgb ushr 24) and 0xFF) > 0) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                color = strokeArgb
            }
            canvas.drawRoundRect(rect, radiusPx, radiusPx, strokePaint)
        }

        return bitmap
    }
}

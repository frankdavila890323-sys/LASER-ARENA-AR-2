package com.frankdavila.laserarenaar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

class TargetOverlay(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF35D07F.toInt()
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 2.5f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) * 0.105f
        canvas.drawCircle(cx, cy, radius, paint)
        canvas.drawCircle(cx, cy, radius * 0.12f, paint)
        canvas.drawLine(cx - radius * 1.55f, cy, cx - radius * 0.72f, cy, paint)
        canvas.drawLine(cx + radius * 0.72f, cy, cx + radius * 1.55f, cy, paint)
        canvas.drawLine(cx, cy - radius * 1.55f, cx, cy - radius * 0.72f, paint)
        canvas.drawLine(cx, cy + radius * 0.72f, cx, cy + radius * 1.55f, paint)
        val r = radius * 2.1f
        paint.alpha = 110
        canvas.drawRoundRect(RectF(cx-r, cy-r, cx+r, cy+r), radius*.25f, radius*.25f, paint)
        paint.alpha = 255
    }
}

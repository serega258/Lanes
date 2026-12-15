package com.lanos.obd

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

class ChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var title: String = "Напряжение"
    var unit: String = "V"
    var minY: Float = 9f
    var maxY: Float = 15f
    var lineColor: Int = Color.parseColor("#0088FF")
    var points: List<Float> = emptyList()
    var timeLabels: List<String> = emptyList()
    var isDotted: Boolean = false

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#444444")
        strokeWidth = 2f
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 5f
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 28f
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0088FF")
        textSize = 34f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)

        val w = width.toFloat()
        val h = height.toFloat()
        val left = 85f
        val right = w - 25f
        val top = 50f
        val bottom = h - 55f

        // Сетка по Y (5 линий)
        val ySteps = 5
        for (i in 0..ySteps) {
            val y = bottom - (bottom - top) * i / ySteps
            canvas.drawLine(left, y, right, y, gridPaint)
            val valY = minY + (maxY - minY) * i / ySteps
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.textSize = 26f
            canvas.drawText(valY.toInt().toString(), left - 10f, y + 9f, textPaint)
        }

        // Сетка по X (6 линий)
        val xSteps = 6
        for (i in 0..xSteps) {
            val x = left + (right - left) * i / xSteps
            canvas.drawLine(x, top, x, bottom, gridPaint)
            if (timeLabels.isNotEmpty()) {
                val idx = (i * (timeLabels.size - 1) / xSteps).coerceIn(0, timeLabels.size - 1)
                textPaint.textAlign = Paint.Align.CENTER
                textPaint.textSize = 24f
                canvas.drawText(timeLabels[idx], x, bottom + 38f, textPaint)
            }
        }

        // Заголовок
        titlePaint.textAlign = Paint.Align.LEFT
        canvas.drawText(title, left, 36f, titlePaint)

        // Линия графика
        if (points.size >= 2) {
            linePaint.color = lineColor
            if (isDotted) {
                linePaint.style = Paint.Style.STROKE
                linePaint.pathEffect = DashPathEffect(floatArrayOf(6f, 8f), 0f)
            } else {
                linePaint.pathEffect = null
            }
            val path = Path()
            val span = (maxY - minY).coerceAtLeast(0.1f)
            for (i in points.indices) {
                val x = left + (right - left) * i / (points.size - 1).coerceAtLeast(1)
                val norm = ((points[i] - minY) / span).coerceIn(0f, 1f)
                val y = bottom - norm * (bottom - top)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, linePaint)
        }
    }
}

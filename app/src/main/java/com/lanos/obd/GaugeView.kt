package com.lanos.obd

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class GaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var style: Int = STYLE_DARK_WIDGET
        set(value) { field = value; invalidate() }

    var title: String = "RPM"
    var unit: String = "об/мин"
    var minValue: Float = 0f
    var maxValue: Float = 8f
    var majorStep: Float = 1f
    var cyanStart: Float = 1f
    var cyanEnd: Float = 4.5f
    var redStart: Float = 6.5f
    var redEnd: Float = 8f
    var value: Float = 0f
        set(v) { field = v; invalidate() }
    var decimals: Int = 0
    var centerTextColor: Int = Color.parseColor("#00E5FF")

    private val density = resources.displayMetrics.density

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    companion object {
        const val STYLE_DARK_WIDGET = 0
        const val STYLE_CLASSIC_BLUE = 1
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val radius = min(w, h) * 0.43f

        if (style == STYLE_CLASSIC_BLUE) {
            drawClassicBlue(canvas, cx, cy, radius)
        } else {
            drawDarkWidget(canvas, cx, cy, radius)
        }
    }

    private fun drawDarkWidget(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        // Фон
        bgPaint.style = Paint.Style.FILL
        bgPaint.color = Color.parseColor("#141414")
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Внешний обод
        val outerRect = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        bgPaint.style = Paint.Style.FILL
        bgPaint.color = Color.parseColor("#2A2A2A")
        canvas.drawOval(outerRect, bgPaint)

        bgPaint.color = Color.parseColor("#0A0A0A")
        val innerRect = RectF(cx - radius * 0.93f, cy - radius * 0.93f, cx + radius * 0.93f, cy + radius * 0.93f)
        canvas.drawOval(innerRect, bgPaint)

        // Дуги (бирюзовая и красная)
        val startAngle = 140f
        val sweepTotal = 260f
        val arcRect = RectF(cx - radius * 0.86f, cy - radius * 0.86f, cx + radius * 0.86f, cy + radius * 0.86f)

        val span = (maxValue - minValue).coerceAtLeast(1f)
        arcPaint.style = Paint.Style.STROKE
        arcPaint.strokeWidth = radius * 0.07f
        arcPaint.strokeCap = Paint.Cap.BUTT

        // Бирюзовая зона
        if (cyanEnd > cyanStart) {
            val s = startAngle + ((cyanStart - minValue) / span) * sweepTotal
            val sw = ((cyanEnd - cyanStart) / span) * sweepTotal
            arcPaint.color = Color.parseColor("#00D8C8")
            canvas.drawArc(arcRect, s, sw, false, arcPaint)
        }
        // Красная зона
        if (redEnd > redStart) {
            val s = startAngle + ((redStart - minValue) / span) * sweepTotal
            val sw = ((redEnd - redStart) / span) * sweepTotal
            arcPaint.color = Color.parseColor("#E53935")
            canvas.drawArc(arcRect, s, sw, false, arcPaint)
        }

        // Деления
        val tickCount = ((maxValue - minValue) / majorStep).toInt().coerceIn(4, 20)
        val subTicks = 5
        val totalTicks = tickCount * subTicks
        tickPaint.strokeCap = Paint.Cap.ROUND

        for (i in 0..totalTicks) {
            val frac = i.toFloat() / totalTicks
            val angleDeg = startAngle + frac * sweepTotal
            val angleRad = Math.toRadians(angleDeg.toDouble())
            val isMajor = i % subTicks == 0
            val tickLen = if (isMajor) radius * 0.10f else radius * 0.05f
            val strokeW = if (isMajor) 2.2f * density else 1.1f * density

            val r1 = radius * 0.82f
            val r2 = r1 - tickLen
            val x1 = cx + cos(angleRad).toFloat() * r1
            val y1 = cy + sin(angleRad).toFloat() * r1
            val x2 = cx + cos(angleRad).toFloat() * r2
            val y2 = cy + sin(angleRad).toFloat() * r2

            tickPaint.strokeWidth = strokeW
            tickPaint.color = if (isMajor && frac > 0.78f) Color.parseColor("#FF5252") else Color.WHITE
            canvas.drawLine(x1, y1, x2, y2, tickPaint)

            if (isMajor) {
                val numVal = minValue + (i / subTicks) * majorStep
                val label = if (numVal % 1f == 0f) numVal.toInt().toString() else String.format("%.1f", numVal)
                textPaint.color = if (frac > 0.78f) Color.parseColor("#FF5252") else Color.WHITE
                textPaint.textSize = radius * 0.14f
                textPaint.textAlign = Paint.Align.CENTER
                val rText = radius * 0.66f
                val tx = cx + cos(angleRad).toFloat() * rText
                val ty = cy + sin(angleRad).toFloat() * rText + textPaint.textSize * 0.35f
                canvas.drawText(label, tx, ty, textPaint)
            }
        }

        // Стрелка
        val clamped = value.coerceIn(minValue, maxValue)
        val needleFrac = (clamped - minValue) / span
        val needleAngle = Math.toRadians((startAngle + needleFrac * sweepTotal).toDouble())
        val needleLen = radius * 0.65f
        val nx = cx + cos(needleAngle).toFloat() * needleLen
        val ny = cy + sin(needleAngle).toFloat() * needleLen

        needlePaint.color = Color.parseColor("#FFB300")
        needlePaint.strokeWidth = radius * 0.045f
        needlePaint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx, cy, nx, ny, needlePaint)

        // Центральный кружок
        bgPaint.color = Color.parseColor("#1A1A1A")
        canvas.drawCircle(cx, cy, radius * 0.36f, bgPaint)
        bgPaint.style = Paint.Style.STROKE
        bgPaint.strokeWidth = 2f * density
        bgPaint.color = Color.parseColor("#333333")
        canvas.drawCircle(cx, cy, radius * 0.36f, bgPaint)

        // Значение в центре
        val valStr = if (decimals == 0) value.toInt().toString() else String.format("%.${decimals}f", value)
        textPaint.color = centerTextColor
        textPaint.textSize = radius * 0.28f
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.isFakeBoldText = false
        canvas.drawText(valStr, cx, cy + radius * 0.04f, textPaint)

        // Единицы под значением
        textPaint.color = Color.WHITE
        textPaint.textSize = radius * 0.13f
        canvas.drawText(unit, cx, cy + radius * 0.20f, textPaint)

        // Название снизу
        textPaint.color = Color.WHITE
        textPaint.textSize = radius * 0.16f
        canvas.drawText(title, cx, cy + radius * 0.76f, textPaint)
    }

    private fun drawClassicBlue(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val bgGrad = LinearGradient(0f, 0f, 0f, height.toFloat(),
            Color.parseColor("#0D47A1"), Color.parseColor("#041E42"), Shader.TileMode.CLAMP)
        bgPaint.style = Paint.Style.FILL
        bgPaint.shader = bgGrad
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        bgPaint.shader = null

        val startAngle = 140f
        val sweepTotal = 260f
        val span = (maxValue - minValue).coerceAtLeast(1f)

        // Внешняя белая дуга
        val arcRect = RectF(cx - radius * 0.88f, cy - radius * 0.88f, cx + radius * 0.88f, cy + radius * 0.88f)
        arcPaint.style = Paint.Style.STROKE
        arcPaint.strokeWidth = radius * 0.035f
        arcPaint.color = Color.WHITE
        canvas.drawArc(arcRect, startAngle, sweepTotal, false, arcPaint)

        // Красная зона
        if (redEnd > redStart) {
            val s = startAngle + ((redStart - minValue) / span) * sweepTotal
            val sw = ((redEnd - redStart) / span) * sweepTotal
            val redRect = RectF(cx - radius * 0.88f, cy - radius * 0.88f, cx + radius * 0.88f, cy + radius * 0.88f)
            arcPaint.strokeWidth = radius * 0.085f
            arcPaint.color = Color.RED
            canvas.drawArc(redRect, s, sw, false, arcPaint)
        }

        // Деления и цифры
        val tickCount = ((maxValue - minValue) / majorStep).toInt().coerceIn(4, 12)
        val subTicks = 4
        val totalTicks = tickCount * subTicks
        for (i in 0..totalTicks) {
            val frac = i.toFloat() / totalTicks
            val angleRad = Math.toRadians((startAngle + frac * sweepTotal).toDouble())
            val isMajor = i % subTicks == 0
            val r1 = radius * 0.90f
            val r2 = if (isMajor) radius * 0.84f else radius * 0.87f
            val x1 = cx + cos(angleRad).toFloat() * r1
            val y1 = cy + sin(angleRad).toFloat() * r1
            val x2 = cx + cos(angleRad).toFloat() * r2
            val y2 = cy + sin(angleRad).toFloat() * r2

            tickPaint.color = Color.WHITE
            tickPaint.strokeWidth = if (isMajor) 3f * density else 1.5f * density
            canvas.drawLine(x1, y1, x2, y2, tickPaint)

            if (isMajor) {
                val numVal = minValue + (i / subTicks) * majorStep
                textPaint.color = Color.WHITE
                textPaint.textSize = radius * 0.16f
                textPaint.textAlign = Paint.Align.CENTER
                val rText = radius * 0.73f
                val tx = cx + cos(angleRad).toFloat() * rText
                val ty = cy + sin(angleRad).toFloat() * rText + textPaint.textSize * 0.35f
                canvas.drawText(numVal.toInt().toString(), tx, ty, textPaint)
            }
        }

        // Стрелка
        val clamped = value.coerceIn(minValue, maxValue)
        val needleFrac = (clamped - minValue) / span
        val needleAngle = Math.toRadians((startAngle + needleFrac * sweepTotal).toDouble())
        val needleLen = radius * 0.72f
        val nx = cx + cos(needleAngle).toFloat() * needleLen
        val ny = cy + sin(needleAngle).toFloat() * needleLen

        needlePaint.color = Color.RED
        needlePaint.strokeWidth = radius * 0.045f
        needlePaint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx, cy, nx, ny, needlePaint)

        bgPaint.style = Paint.Style.FILL
        bgPaint.color = Color.GRAY
        canvas.drawCircle(cx, cy, radius * 0.085f, bgPaint)

        // Цифровое значение в центре ниже оси
        textPaint.color = Color.WHITE
        textPaint.textSize = radius * 0.22f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(value.toInt().toString(), cx, cy + radius * 0.45f, textPaint)

        // Подпись и единицы
        textPaint.textSize = radius * 0.14f
        canvas.drawText(title, cx, cy + radius * 0.68f, textPaint)
        canvas.drawText(unit, cx, cy + radius * 0.86f, textPaint)
    }
}

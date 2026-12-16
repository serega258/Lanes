package com.lanos.obd

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class DashboardView(context: Context) : View(context) {

    private val baseW = 1400f
    private val baseH = 690f
    private var scale = 1f
    private var offX = 0f
    private var offY = 0f
    private var rotatedPortrait = false

    private val bgDark = Color.parseColor("#2E2E2E")
    private val yellow = Color.parseColor("#FFD54F")
    private val white = Color.WHITE
    private val cyan = Color.parseColor("#00E5FF")
    private val red = Color.parseColor("#F44336")
    private val green = Color.parseColor("#4CAF50")

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
    }
    private val thinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val resetBtnRect = RectF(645f, 650f, 775f, 686f)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        canvas.drawColor(bgDark)

        rotatedPortrait = height > width

        canvas.save()
        if (rotatedPortrait) {
            canvas.translate(width.toFloat(), 0f)
            canvas.rotate(90f)
            val cw = height.toFloat()
            val ch = width.toFloat()
            scale = min(cw / baseW, ch / baseH)
            offX = (cw - baseW * scale) / 2f
            offY = (ch - baseH * scale) / 2f
            canvas.translate(offX, offY)
            canvas.scale(scale, scale)
        } else {
            val cw = width.toFloat()
            val ch = height.toFloat()
            scale = min(cw / baseW, ch / baseH)
            offX = (cw - baseW * scale) / 2f
            offY = (ch - baseH * scale) / 2f
            canvas.translate(offX, offY)
            canvas.scale(scale, scale)
        }

        try {
            drawThermometers(canvas)
            drawMainGauges(canvas)
            drawRealLanosIndicators(canvas)
            drawFuelInfoPanel(canvas)
            drawPedalBar(canvas)
            drawFieldsRow(canvas)
            drawFuelBlock(canvas)
            drawRightColumn(canvas)
        } catch (_: Exception) {
        }

        canvas.restore()
    }

    private fun drawThermometers(canvas: Canvas) {
        drawThermometer(canvas, 42f, "tEng", ObdManager.coolant.toFloat(), -30f, 100f)
        drawThermometer(canvas, 104f, "tAtm", ObdManager.iat.toFloat(), -30f, 100f)
    }

    private fun drawThermometer(canvas: Canvas, x: Float, label: String, value: Float, minV: Float, maxV: Float) {
        val top = 115f
        val bottom = 480f
        val tubeW = 16f

        textPaint.color = yellow
        textPaint.textSize = 17f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(label, x + tubeW / 2f + 4f, 38f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(x, 50f, x + tubeW + 12f, 82f, paint)
        paint.color = white
        textPaint.textSize = 17f
        canvas.drawText(value.toInt().toString(), x + tubeW / 2f + 6f, 75f, textPaint)

        textPaint.textSize = 13f
        textPaint.textAlign = Paint.Align.RIGHT
        for (t in -30..100 step 10) {
            val y = bottom - (t - minV) / (maxV - minV) * (bottom - top)
            textPaint.color = Color.parseColor("#AAAAAA")
            canvas.drawText(t.toString(), x - 6f, y + 4f, textPaint)
        }

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#1A1A1A")
        canvas.drawRoundRect(RectF(x, top, x + tubeW, bottom), 6f, 6f, paint)

        val grad = LinearGradient(
            x, bottom, x, top,
            intArrayOf(Color.parseColor("#2196F3"), Color.parseColor("#FFEB3B"), Color.parseColor("#F44336")),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        paint.shader = grad
        val clamped = value.coerceIn(minV, maxV)
        val fillTop = bottom - (clamped - minV) / (maxV - minV) * (bottom - top)
        canvas.drawRoundRect(RectF(x, fillTop, x + tubeW, bottom), 6f, 6f, paint)
        paint.shader = null
    }

    private fun drawMainGauges(canvas: Canvas) {
        drawBigCircleGauge(
            canvas,
            cx = 305f, cy = 195f, r = 142f,
            minV = 0f, maxV = 80f, step = 10f,
            value = (ObdManager.rpm / 100.0).toFloat(),
            centerLabel = "x100",
            needleColor = cyan,
            redStart = 65f, redEnd = 80f
        )

        drawBigCircleGauge(
            canvas,
            cx = 640f, cy = 195f, r = 142f,
            minV = 0f, maxV = 240f, step = 20f,
            value = ObdManager.speed.toFloat(),
            centerLabel = "Km/h",
            needleColor = Color.parseColor("#FFEB3B"),
            redStart = 180f, redEnd = 240f
        )

        val odo = String.format(Locale.US, "%06d", (ObdManager.distTripKm.toInt() % 1000000))
        val boxW = 21f
        val boxH = 25f
        val totalW = odo.length * boxW
        val boxX = 640f - totalW / 2f
        val boxY = 296f
        for (i in odo.indices) {
            val x = boxX + i * boxW
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#E0E0E0")
            canvas.drawRect(x, boxY, x + boxW - 2f, boxY + boxH, paint)
            textPaint.color = Color.BLACK
            textPaint.textSize = 19f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(odo[i].toString(), x + boxW / 2f - 1f, boxY + 19f, textPaint)
        }
    }

    private fun drawBigCircleGauge(
        canvas: Canvas,
        cx: Float, cy: Float, r: Float,
        minV: Float, maxV: Float, step: Float,
        value: Float, centerLabel: String,
        needleColor: Int, redStart: Float, redEnd: Float
    ) {
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        canvas.drawCircle(cx, cy, r, paint)

        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.strokeWidth = 6f
        canvas.drawCircle(cx, cy, r, paint)

        val startAngle = 135f
        val sweepTotal = 270f

        val arcRect = RectF(cx - r + 14f, cy - r + 14f, cx + r - 14f, cy + r - 14f)
        thinPaint.strokeWidth = 10f
        thinPaint.color = red
        val rs = startAngle + ((redStart - minV) / (maxV - minV)) * sweepTotal
        val re = startAngle + ((redEnd - minV) / (maxV - minV)) * sweepTotal
        canvas.drawArc(arcRect, rs, re - rs, false, thinPaint)

        var v = minV
        while (v <= maxV + 0.001f) {
            val frac = (v - minV) / (maxV - minV)
            val angleDeg = startAngle + frac * sweepTotal
            val rad = Math.toRadians(angleDeg.toDouble())

            val r1 = r - 16f
            val r2 = r - 34f
            val x1 = cx + cos(rad).toFloat() * r1
            val y1 = cy + sin(rad).toFloat() * r1
            val x2 = cx + cos(rad).toFloat() * r2
            val y2 = cy + sin(rad).toFloat() * r2
            thinPaint.color = if (v >= redStart) red else Color.parseColor("#80DEEA")
            thinPaint.strokeWidth = 4f
            canvas.drawLine(x1, y1, x2, y2, thinPaint)

            val sub = 4
            for (s in 1 until sub) {
                val f2 = frac + (s.toFloat() / sub) * (step / (maxV - minV))
                if (f2 <= 1f) {
                    val a2 = Math.toRadians((startAngle + f2 * sweepTotal).toDouble())
                    val x3 = cx + cos(a2).toFloat() * (r - 16f)
                    val y3 = cy + sin(a2).toFloat() * (r - 16f)
                    val x4 = cx + cos(a2).toFloat() * (r - 26f)
                    val y4 = cy + sin(a2).toFloat() * (r - 26f)
                    thinPaint.strokeWidth = 2f
                    canvas.drawLine(x3, y3, x4, y4, thinPaint)
                }
            }

            textPaint.color = if (v >= redStart) red else white
            textPaint.textSize = 21f
            textPaint.textAlign = Paint.Align.CENTER
            val rt = r - 58f
            val tx = cx + cos(rad).toFloat() * rt
            val ty = cy + sin(rad).toFloat() * rt + 8f
            canvas.drawText(v.toInt().toString(), tx, ty, textPaint)

            v += step
        }

        val clamped = value.coerceIn(minV, maxV)
        val nf = (clamped - minV) / (maxV - minV)
        val na = Math.toRadians((startAngle + nf * sweepTotal).toDouble())
        val nl = r - 48f
        val nx = cx + cos(na).toFloat() * nl
        val ny = cy + sin(na).toFloat() * nl

        paint.style = Paint.Style.STROKE
        paint.color = needleColor
        paint.strokeWidth = 7f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx, cy, nx, ny, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#555555")
        canvas.drawCircle(cx, cy, 12f, paint)

        textPaint.color = white
        textPaint.textSize = 20f
        canvas.drawText(centerLabel, cx, cy - 10f, textPaint)

        textPaint.color = needleColor
        textPaint.textSize = 42f
        canvas.drawText(value.toInt().toString(), cx, cy + 45f, textPaint)
    }

    private fun drawRealLanosIndicators(canvas: Canvas) {
        val y = 350f
        drawPill(canvas, 175f, y, 78f, "CE", ObdManager.milOn, red)
        drawPill(canvas, 268f, y, 88f, "FAN", ObdManager.coolant > 97.0, Color.parseColor("#FF9800"))
        val loop = ObdManager.coolant > 60.0 && ObdManager.rpm > 400.0
        drawPill(canvas, 370f, y, 96f, "LOOP", loop, green)
        val eco = ObdManager.speed > 30 && ObdManager.instantL100 in 1.0..9.0
        drawPill(canvas, 480f, y, 84f, "Eco", eco, Color.parseColor("#66BB6A"))
    }

    private fun drawPill(canvas: Canvas, x: Float, y: Float, w: Float, text: String, active: Boolean, activeColor: Int) {
        val h = 23f
        paint.style = Paint.Style.FILL
        paint.color = if (active) activeColor else Color.parseColor("#444444")
        canvas.drawRoundRect(RectF(x, y, x + w, y + h), 11f, 11f, paint)
        textPaint.color = if (active) Color.BLACK else Color.parseColor("#CCCCCC")
        textPaint.textSize = 12f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(text, x + w / 2f, y + 16f, textPaint)
    }

    private fun drawFuelInfoPanel(canvas: Canvas) {
        val panelRect = RectF(140f, 382f, 785f, 498f)
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#262626")
        canvas.drawRoundRect(panelRect, 8f, 8f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#555555")
        paint.strokeWidth = 1.5f
        canvas.drawRoundRect(panelRect, 8f, 8f, paint)

        val isMoving = ObdManager.speed > 3.0 && ObdManager.rpm > 300.0
        val instValue = if (isMoving) ObdManager.instantL100 else ObdManager.instantLph
        val instUnit = if (isMoving) "л/100км" else "л/ч"
        val instColor = when {
            !isMoving -> Color.parseColor("#90A4AE")
            ObdManager.instantL100 > 18.0 -> red
            ObdManager.instantL100 > 12.0 -> Color.parseColor("#FFB300")
            else -> Color.parseColor("#4CAF50")
        }

        textPaint.color = yellow
        textPaint.textSize = 14f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Мгновенный расход", 155f, 404f, textPaint)

        textPaint.color = instColor
        textPaint.textSize = 30f
        canvas.drawText(String.format(Locale.US, "%.1f", instValue), 155f, 440f, textPaint)

        textPaint.color = Color.parseColor("#CCCCCC")
        textPaint.textSize = 13f
        canvas.drawText(instUnit, 265f, 438f, textPaint)

        textPaint.color = yellow
        textPaint.textSize = 14f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Средний расход", 475f, 404f, textPaint)

        textPaint.color = white
        textPaint.textSize = 30f
        canvas.drawText(String.format(Locale.US, "%.1f", ObdManager.avgL100), 475f, 440f, textPaint)

        textPaint.color = Color.parseColor("#CCCCCC")
        textPaint.textSize = 13f
        canvas.drawText("л/100км", 580f, 438f, textPaint)

        textPaint.color = yellow
        textPaint.textSize = 14f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("За поездку", 155f, 466f, textPaint)

        textPaint.color = Color.parseColor("#00E5FF")
        textPaint.textSize = 23f
        canvas.drawText(String.format(Locale.US, "%.2f", ObdManager.fuelUsedTripL), 155f, 492f, textPaint)

        textPaint.color = Color.parseColor("#CCCCCC")
        textPaint.textSize = 13f
        canvas.drawText("л", 238f, 490f, textPaint)

        textPaint.color = yellow
        textPaint.textSize = 14f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Стоимость поездки", 475f, 466f, textPaint)

        textPaint.color = Color.parseColor("#B388FF")
        textPaint.textSize = 23f
        canvas.drawText(String.format(Locale.US, "%.0f", ObdManager.costTrip), 475f, 492f, textPaint)

        textPaint.color = Color.parseColor("#CCCCCC")
        textPaint.textSize = 13f
        canvas.drawText("₽", 555f, 490f, textPaint)
    }

    private fun drawPedalBar(canvas: Canvas) {
        val x = 140f
        val y = 526f
        val w = 645f
        val h = 15f

        textPaint.color = yellow
        textPaint.textSize = 13f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Педаль газа (TPS) ${ObdManager.tps.toInt()}%", x, 518f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRoundRect(RectF(x, y, x + w, y + h), 4f, 4f, paint)

        val frac = (ObdManager.tps / 100.0).coerceIn(0.0, 1.0).toFloat()
        val grad = LinearGradient(
            x, y, x + w, y,
            intArrayOf(Color.parseColor("#4CAF50"), Color.parseColor("#FFEB3B"), Color.parseColor("#F44336")),
            null, Shader.TileMode.CLAMP
        )
        paint.shader = grad
        canvas.drawRoundRect(RectF(x, y, x + w * frac, y + h), 4f, 4f, paint)
        paint.shader = null

        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#666666")
        paint.strokeWidth = 1.5f
        canvas.drawRoundRect(RectF(x, y, x + w, y + h), 4f, 4f, paint)
    }

    private fun drawFieldsRow(canvas: Canvas) {
        drawField(canvas, 175f, 575f, "Duty cycle", String.format(Locale.US, "%.0f", ObdManager.dutyCycle))
        drawField(canvas, 475f, 575f, "Время форсунки", String.format(Locale.US, "%.2f", ObdManager.injectionMs))
        drawField(canvas, 175f, 615f, "Сеть V.", String.format(Locale.US, "%.1f", ObdManager.batteryV))
        drawField(canvas, 475f, 615f, "O₂", String.format(Locale.US, "%.2f", ObdManager.o2Volt))
    }

    private fun drawField(canvas: Canvas, x: Float, y: Float, label: String, value: String) {
        textPaint.color = yellow
        textPaint.textSize = 15f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(label, x, y, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(x + 150f, y - 19f, x + 225f, y + 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#888888")
        paint.strokeWidth = 2f
        canvas.drawRect(x + 150f, y - 19f, x + 225f, y + 6f, paint)

        textPaint.color = white
        textPaint.textSize = 15f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(value, x + 187f, y + 1f, textPaint)
    }

    private fun drawFuelBlock(canvas: Canvas) {
        val rect = RectF(140f, 642f, 785f, 692f)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#666666")
        paint.strokeWidth = 2f
        canvas.drawRect(rect, paint)

        val l100avg = if (ObdManager.avgL100 <= 0.0) "---" else String.format(Locale.US, "%.1f", ObdManager.avgL100)
        val lph = if (ObdManager.instantLph <= 0.0) "---" else String.format(Locale.US, "%.1f", ObdManager.instantLph)
        val l100inst = if (ObdManager.speed < 5.0) "---" else String.format(Locale.US, "%.1f", ObdManager.instantL100)

        textPaint.color = white
        textPaint.textSize = 13f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Ср. расход: $l100avg л/100км", 152f, 671f, textPaint)
        canvas.drawText("Мгновенный: $l100inst л/100км | $lph л/ч", 395f, 671f, textPaint)

        resetBtnRect.set(645f, 650f, 775f, 686f)
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#555555")
        canvas.drawRoundRect(resetBtnRect, 10f, 10f, paint)
        textPaint.color = white
        textPaint.textSize = 15f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("Обнулить", resetBtnRect.centerX(), resetBtnRect.centerY() + 6f, textPaint)
    }

    private fun drawRightColumn(canvas: Canvas) {
        drawMapBar(canvas)
        drawThrottleBar(canvas)
        drawMiniGauge(canvas, 1140f, 165f, 65f, -30f, 30f, ObdManager.stft.toFloat(), "Коррекция краткосрочная %")
        drawMixtureBar(canvas)
        drawMiniGauge(canvas, 1140f, 405f, 65f, -30f, 30f, ObdManager.ltft.toFloat(), "Коррекция долговременная %")
        drawMiniGauge(canvas, 1140f, 600f, 62f, -10f, 50f, ObdManager.timing.toFloat(), "Опережение зажигания °")
    }

    private fun drawMapBar(canvas: Canvas) {
        val x = 810f
        val top = 85f
        val bottom = 485f
        val w = 22f

        textPaint.color = yellow
        textPaint.textSize = 19f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("MAP", 805f, 36f, textPaint)
        canvas.drawText("${ObdManager.mapKpa.toInt()} кПа", 805f, 60f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(x, top, x + w, bottom, paint)

        val maxKpa = 110f
        val frac = (ObdManager.mapKpa / maxKpa).coerceIn(0.0, 1.0)
        val fillTop = bottom - frac.toFloat() * (bottom - top)
        paint.color = Color.parseColor("#00E5CC")
        canvas.drawRect(x, fillTop, x + w, bottom, paint)

        textPaint.color = Color.parseColor("#AAAAAA")
        textPaint.textSize = 12f
        textPaint.textAlign = Paint.Align.LEFT
        for (k in 0..100 step 10) {
            val y = bottom - (k / maxKpa) * (bottom - top)
            thinPaint.color = Color.parseColor("#AAAAAA")
            thinPaint.strokeWidth = 1.5f
            canvas.drawLine(x + w, y, x + w + 6f, y, thinPaint)
            canvas.drawText(k.toString(), x + w + 10f, y + 4f, textPaint)
        }
    }

    private fun drawThrottleBar(canvas: Canvas) {
        val x = 920f
        val y = 38f
        val w = 445f
        val h = 24f

        textPaint.color = yellow
        textPaint.textSize = 16f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Дросс. % v", x, y - 6f, textPaint)

        textPaint.color = white
        textPaint.textSize = 17f
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("${ObdManager.tps.toInt()}", x + w, y - 6f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(x, y, x + w, y + h, paint)

        val grad = LinearGradient(x, y, x + w, y, intArrayOf(green, Color.YELLOW, red), null, Shader.TileMode.CLAMP)
        paint.shader = grad
        val fw = (ObdManager.tps / 100.0).coerceIn(0.0, 1.0).toFloat() * w
        canvas.drawRect(x, y, x + fw, y + h, paint)
        paint.shader = null
    }

    private fun drawMixtureBar(canvas: Canvas) {
        val x = 940f
        val y = 272f
        val w = 405f
        val h = 18f

        textPaint.color = yellow
        textPaint.textSize = 16f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Топливная смесь", x, y - 8f, textPaint)

        val grad = LinearGradient(
            x, y, x + w, y,
            intArrayOf(Color.parseColor("#4CAF50"), Color.parseColor("#FFEB3B"), Color.parseColor("#F44336")),
            null, Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.FILL
        paint.shader = grad
        canvas.drawRect(x, y, x + w, y + h, paint)
        paint.shader = null

        val mfrac = ((ObdManager.mixture + 1.0) / 2.0).coerceIn(0.0, 1.0).toFloat()
        val mx = x + mfrac * w
        paint.color = Color.WHITE
        canvas.drawRect(mx - 2f, y - 4f, mx + 2f, y + h + 4f, paint)

        textPaint.color = Color.parseColor("#CCCCCC")
        textPaint.textSize = 12f
        canvas.drawText("Бедная", x, y + h + 16f, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Богатая", x + w, y + h + 16f, textPaint)
    }

    private fun drawMiniGauge(
        canvas: Canvas,
        cx: Float, cy: Float, r: Float,
        minV: Float, maxV: Float, value: Float,
        title: String
    ) {
        textPaint.color = yellow
        textPaint.textSize = 14f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(title, cx, cy - r - 12f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(cx - r, cy - r, cx + r, cy + r, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#666666")
        paint.strokeWidth = 2f
        canvas.drawRect(cx - r, cy - r, cx + r, cy + r, paint)

        val startAngle = 150f
        val sweep = 240f

        for (i in 0..6) {
            val f = i / 6f
            val ang = Math.toRadians((startAngle + f * sweep).toDouble())
            val x1 = cx + cos(ang).toFloat() * (r - 9f)
            val y1 = cy + sin(ang).toFloat() * (r - 9f)
            val x2 = cx + cos(ang).toFloat() * (r - 18f)
            val y2 = cy + sin(ang).toFloat() * (r - 18f)
            thinPaint.color = Color.parseColor("#80DEEA")
            thinPaint.strokeWidth = 2f
            canvas.drawLine(x1, y1, x2, y2, thinPaint)

            val labelV = minV + (maxV - minV) * f
            textPaint.color = Color.parseColor("#CCCCCC")
            textPaint.textSize = 10f
            val lx = cx + cos(ang).toFloat() * (r - 30f)
            val ly = cy + sin(ang).toFloat() * (r - 30f) + 4f
            canvas.drawText(labelV.toInt().toString(), lx, ly, textPaint)
        }

        val clamped = value.coerceIn(minV, maxV)
        val frac = (clamped - minV) / (maxV - minV)
        val ang = Math.toRadians((startAngle + frac * sweep).toDouble())
        val nx = cx + cos(ang).toFloat() * (r - 22f)
        val ny = cy + sin(ang).toFloat() * (r - 22f)
        paint.style = Paint.Style.STROKE
        paint.color = red
        paint.strokeWidth = 3f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx, cy, nx, ny, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#555555")
        canvas.drawCircle(cx, cy, 5f, paint)

        textPaint.color = white
        textPaint.textSize = 15f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(String.format(Locale.US, "%.0f", value), cx, cy + r - 6f, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val lx: Float
            val ly: Float
            if (rotatedPortrait) {
                lx = (event.y - offX) / scale
                ly = (width - event.x - offY) / scale
            } else {
                lx = (event.x - offX) / scale
                ly = (event.y - offY) / scale
            }
            if (resetBtnRect.contains(lx, ly)) {
                ObdManager.resetStats(context)
                ObdManager.resetAccel()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

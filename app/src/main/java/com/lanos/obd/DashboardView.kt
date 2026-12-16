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

    private val baseW = 1000f
    private val baseH = 680f
    private var scale = 1f
    private var offX = 0f
    private var offY = 0f

    private val bgDark = Color.parseColor("#2E2E2E")
    private val panelBg = Color.parseColor("#252525")
    private val yellow = Color.parseColor("#FFD54F")
    private val white = Color.WHITE
    private val grey = Color.parseColor("#777777")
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

    // Область кнопки "Обнулить" в базовых координатах
    private val resetBtnRect = RectF(470f, 595f, 610f, 650f)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(bgDark)

        scale = min(width / baseW, height / baseH)
        offX = (width - baseW * scale) / 2f
        offY = (height - baseH * scale) / 2f

        canvas.save()
        canvas.translate(offX, offY)
        canvas.scale(scale, scale)

        drawThermometers(canvas)
        drawMainGauges(canvas)
        drawIndicatorsAndFields(canvas)
        drawFuelBlock(canvas)
        drawRightColumn(canvas)

        canvas.restore()
    }

    // === ЛЕВЫЕ ТЕРМОМЕТРЫ tEng и tAtm ===
    private fun drawThermometers(canvas: Canvas) {
        drawThermometer(canvas, 40f, "tEng", ObdManager.coolant.toFloat(), -30f, 100f)
        drawThermometer(canvas, 95f, "tAtm", ObdManager.iat.toFloat(), -30f, 100f)
    }

    private fun drawThermometer(canvas: Canvas, x: Float, label: String, value: Float, minV: Float, maxV: Float) {
        val top = 110f
        val bottom = 500f
        val tubeW = 18f

        // Заголовок и значение
        textPaint.color = yellow
        textPaint.textSize = 18f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(label, x + tubeW / 2f, 40f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(x, 50f, x + tubeW + 8f, 80f, paint)
        paint.color = white
        textPaint.textSize = 18f
        canvas.drawText(value.toInt().toString(), x + tubeW / 2f + 4f, 74f, textPaint)

        // Шкала слева от трубки
        textPaint.textSize = 14f
        textPaint.textAlign = Paint.Align.RIGHT
        for (t in -30..100 step 10) {
            val y = bottom - (t - minV) / (maxV - minV) * (bottom - top)
            textPaint.color = Color.parseColor("#AAAAAA")
            canvas.drawText(t.toString(), x - 6f, y + 5f, textPaint)
        }

        // Фон трубки
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#1A1A1A")
        canvas.drawRoundRect(RectF(x, top, x + tubeW, bottom), 6f, 6f, paint)

        // Градиент (синий -> жёлтый -> красный)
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

    // === ДВА БОЛЬШИХ ЦИФЕРБЛАТА ===
    private fun drawMainGauges(canvas: Canvas) {
        // Тахометр x100 (0..80)
        drawBigCircleGauge(
            canvas,
            cx = 250f, cy = 195f, r = 145f,
            minV = 0f, maxV = 80f, step = 10f,
            value = (ObdManager.rpm / 100.0).toFloat(),
            centerLabel = "x100",
            needleColor = cyan,
            redStart = 65f, redEnd = 80f
        )

        // Спидометр Km/h (0..240)
        drawBigCircleGauge(
            canvas,
            cx = 510f, cy = 195f, r = 145f,
            minV = 0f, maxV = 240f, step = 20f,
            value = ObdManager.speed.toFloat(),
            centerLabel = "Km/h",
            needleColor = Color.parseColor("#FFEB3B"),
            redStart = 180f, redEnd = 240f
        )

        // Одометр под спидометром (пробег поездки)
        val odo = String.format(Locale.US, "%06d", (ObdManager.distTripKm.toInt() % 1000000))
        val boxX = 430f
        val boxY = 315f
        val boxW = 24f
        val boxH = 28f
        for (i in odo.indices) {
            val x = boxX + i * boxW
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#E0E0E0")
            canvas.drawRect(x, boxY, x + boxW - 2f, boxY + boxH, paint)
            textPaint.color = Color.BLACK
            textPaint.textSize = 22f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(odo[i].toString(), x + boxW / 2f - 1f, boxY + 22f, textPaint)
        }
    }

    private fun drawBigCircleGauge(
        canvas: Canvas,
        cx: Float, cy: Float, r: Float,
        minV: Float, maxV: Float, step: Float,
        value: Float, centerLabel: String,
        needleColor: Int, redStart: Float, redEnd: Float
    ) {
        // Чёрный круг + белая обводка
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        canvas.drawCircle(cx, cy, r, paint)

        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.strokeWidth = 6f
        canvas.drawCircle(cx, cy, r, paint)

        val startAngle = 135f
        val sweepTotal = 270f

        // Красная зона
        val arcRect = RectF(cx - r + 14f, cy - r + 14f, cx + r - 14f, cy + r - 14f)
        thinPaint.strokeWidth = 10f
        thinPaint.color = red
        val rs = startAngle + ((redStart - minV) / (maxV - minV)) * sweepTotal
        val re = startAngle + ((redEnd - minV) / (maxV - minV)) * sweepTotal
        canvas.drawArc(arcRect, rs, re - rs, false, thinPaint)

        // Деления и цифры
        var v = minV
        while (v <= maxV + 0.001f) {
            val frac = (v - minV) / (maxV - minV)
            val angleDeg = startAngle + frac * sweepTotal
            val rad = Math.toRadians(angleDeg.toDouble())
            val isMajor = true

            val r1 = r - 16f
            val r2 = r - 34f
            val x1 = cx + cos(rad).toFloat() * r1
            val y1 = cy + sin(rad).toFloat() * r1
            val x2 = cx + cos(rad).toFloat() * r2
            val y2 = cy + sin(rad).toFloat() * r2
            thinPaint.color = if (v >= redStart) red else Color.parseColor("#80DEEA")
            thinPaint.strokeWidth = 4f
            canvas.drawLine(x1, y1, x2, y2, thinPaint)

            // Промежуточные деления (мелкие) 4 штуки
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

            if (isMajor) {
                val label = if (v % 1f == 0f) v.toInt().toString() else String.format(Locale.US, "%.0f", v)
                textPaint.color = if (v >= redStart) red else white
                textPaint.textSize = 22f
                textPaint.textAlign = Paint.Align.CENTER
                val rt = r - 58f
                val tx = cx + cos(rad).toFloat() * rt
                val ty = cy + sin(rad).toFloat() * rt + 8f
                canvas.drawText(label, tx, ty, textPaint)
            }
            v += step
        }

        // Стрелка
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

        // Ось
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#555555")
        canvas.drawCircle(cx, cy, 12f, paint)

        // Подпись в центре
        textPaint.color = white
        textPaint.textSize = 20f
        canvas.drawText(centerLabel, cx, cy - 10f, textPaint)

        // Значение в центре
        textPaint.color = needleColor
        textPaint.textSize = 42f
        val valStr = if (value < 100) value.toInt().toString() else value.toInt().toString()
        canvas.drawText(valStr, cx, cy + 45f, textPaint)

        // Серые плашки под циферблатом (VTEC / CE)
        paint.style = Paint.Style.FILL
        paint.color = if (centerLabel == "x100") Color.parseColor("#444444") else if (ObdManager.milOn) red else Color.parseColor("#444444")
        canvas.drawRoundRect(RectF(cx - 42f, cy + r - 24f, cx + 42f, cy + r - 2f), 8f, 8f, paint)
        textPaint.color = white
        textPaint.textSize = 14f
        val plate = if (centerLabel == "x100") "VTEC" else "CE"
        canvas.drawText(plate, cx, cy + r - 7f, textPaint)
    }

    // === ИНДИКАТОРЫ И ПОЛЯ ПОД ЦИФЕРБЛАТАМИ ===
    private fun drawIndicatorsAndFields(canvas: Canvas) {
        val indicators = listOf(
            Triple("VTEC", false, grey),
            Triple("PAS", false, grey),
            Triple("IAB", false, grey),
            Triple("O2 h", false, grey),
            Triple("AC", false, grey),
            Triple("FAN", ObdManager.coolant > 97.0, Color.parseColor("#FF9800")),
            Triple("ALTC", false, grey),

            Triple("VPres", false, grey),
            Triple("Brake", ObdManager.speed < 2.0 && ObdManager.rpm > 400, yellow),
            Triple("SCS", false, grey),
            Triple("Starter", ObdManager.rpm in 50.0..400.0, yellow),
            Triple("AC Cl", false, grey),
            Triple("MR", false, grey),
            Triple("LOOP", ObdManager.coolant > 60.0 && ObdManager.rpm > 400.0, green)
        )

        val startX = 155f
        val startY = 365f
        val w = 56f
        val h = 22f
        val gapX = 6f
        val gapY = 6f

        for ((idx, item) in indicators.withIndex()) {
            val row = idx / 7
            val col = idx % 7
            val x = startX + col * (w + gapX)
            val y = startY + row * (h + gapY)
            paint.style = Paint.Style.FILL
            paint.color = item.third
            canvas.drawRoundRect(RectF(x, y, x + w, y + h), 10f, 10f, paint)
            textPaint.color = if (item.second) Color.BLACK else Color.parseColor("#CCCCCC")
            textPaint.textSize = 12f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(item.first, x + w / 2f, y + 15f, textPaint)
        }

        // Поля: Duty cycle, Время форсунки, Сеть V, O2
        drawField(canvas, 160f, 430f, "Duty cycle", String.format(Locale.US, "%.0f", ObdManager.dutyCycle))
        drawField(canvas, 380f, 430f, "Время форсунки", String.format(Locale.US, "%.2f", ObdManager.injectionMs))
        drawField(canvas, 160f, 475f, "Сеть V.", String.format(Locale.US, "%.1f", ObdManager.batteryV))
        drawField(canvas, 380f, 475f, "O₂", String.format(Locale.US, "%.2f", ObdManager.o2Volt))

        // ECO индикатор (зелёный если экономно)
        val ecoOn = ObdManager.speed > 30 && ObdManager.instantL100 in 1.0..9.0
        paint.color = if (ecoOn) green else Color.parseColor("#555555")
        canvas.drawRoundRect(RectF(355f, 340f, 415f, 360f), 10f, 10f, paint)
        textPaint.color = Color.WHITE
        textPaint.textSize = 12f
        canvas.drawText("Econo", 385f, 354f, textPaint)
    }

    private fun drawField(canvas: Canvas, x: Float, y: Float, label: String, value: String) {
        textPaint.color = yellow
        textPaint.textSize = 18f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(label, x, y, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(x + 150f, y - 20f, x + 230f, y + 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#888888")
        paint.strokeWidth = 2f
        canvas.drawRect(x + 150f, y - 20f, x + 230f, y + 6f, paint)

        textPaint.color = white
        textPaint.textSize = 18f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(value, x + 190f, y + 1f, textPaint)
    }

    // === БЛОК РАСХОДА ===
    private fun drawFuelBlock(canvas: Canvas) {
        val rect = RectF(15f, 530f, 640f, 665f)
        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.strokeWidth = 3f
        canvas.drawRect(rect, paint)

        textPaint.color = yellow
        textPaint.textSize = 20f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Расход", 30f, 558f, textPaint)

        val l100avg = if (ObdManager.avgL100 <= 0.0) "---" else String.format(Locale.US, "%.1f", ObdManager.avgL100)
        val lph = if (ObdManager.instantLph <= 0.0) "---" else String.format(Locale.US, "%.1f", ObdManager.instantLph)
        val l100inst = if (ObdManager.speed < 5.0) "---" else String.format(Locale.US, "%.1f", ObdManager.instantL100)

        textPaint.color = white
        textPaint.textSize = 19f
        canvas.drawText("Литры на 100 ср.: $l100avg", 30f, 595f, textPaint)
        canvas.drawText("Литры на 100 км: $l100inst", 30f, 630f, textPaint)
        canvas.drawText("Литры в час: $lph", 310f, 595f, textPaint)
        canvas.drawText("Литров всего: ${String.format(Locale.US, "%.1f", ObdManager.fuelUsedTotalL)}", 310f, 630f, textPaint)

        // Кнопка Обнулить
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#555555")
        canvas.drawRoundRect(resetBtnRect, 12f, 12f, paint)
        textPaint.color = white
        textPaint.textSize = 20f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("Обнулить", resetBtnRect.centerX(), resetBtnRect.centerY() + 7f, textPaint)
    }

    // === ПРАВАЯ КОЛОНКА ===
    private fun drawRightColumn(canvas: Canvas) {
        // MAP вертикальный бар
        drawMapBar(canvas)

        // Дроссель %
        drawThrottleBar(canvas)

        // Мини-циферблаты STFT, LTFT, УОЗ
        drawMiniGauge(canvas, 875f, 185f, 70f, -30f, 30f, ObdManager.stft.toFloat(), "Коррекция краткосрочная %")
        drawMiniGauge(canvas, 875f, 395f, 70f, -30f, 30f, ObdManager.ltft.toFloat(), "Коррекция долговременная %")
        drawMiniGauge(canvas, 875f, 585f, 70f, -10f, 50f, ObdManager.timing.toFloat(), "Опережение зажигания °")

        // Топливная смесь полоса
        drawMixtureBar(canvas)
    }

    private fun drawMapBar(canvas: Canvas) {
        val x = 670f
        val top = 70f
        val bottom = 500f
        val w = 22f

        textPaint.color = yellow
        textPaint.textSize = 20f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("MAP", 665f, 35f, textPaint)
        canvas.drawText("${ObdManager.mapKpa.toInt()} кПа", 665f, 58f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(x, top, x + w, bottom, paint)

        val maxKpa = 110f
        val frac = (ObdManager.mapKpa / maxKpa).coerceIn(0.0, 1.0)
        val fillTop = bottom - frac.toFloat() * (bottom - top)
        paint.color = Color.parseColor("#00E5CC")
        canvas.drawRect(x, fillTop, x + w, bottom, paint)

        // Шкала справа
        textPaint.color = Color.parseColor("#AAAAAA")
        textPaint.textSize = 13f
        textPaint.textAlign = Paint.Align.LEFT
        for (k in 0..100 step 10) {
            val y = bottom - (k / maxKpa) * (bottom - top)
            canvas.drawLine(x + w, y, x + w + 6f, y, thinPaint.apply { color = Color.parseColor("#AAAAAA"); strokeWidth = 1.5f })
            canvas.drawText(k.toString(), x + w + 10f, y + 5f, textPaint)
        }
    }

    private fun drawThrottleBar(canvas: Canvas) {
        val x = 790f
        val y = 35f
        val w = 190f
        val h = 24f

        textPaint.color = yellow
        textPaint.textSize = 17f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("Дросс. % v", x, y - 5f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(x, y, x + w, y + h, paint)

        val grad = LinearGradient(x, y, x + w, y, intArrayOf(green, Color.YELLOW, red), null, Shader.TileMode.CLAMP)
        paint.shader = grad
        val fw = (ObdManager.tps / 100.0).coerceIn(0.0, 1.0).toFloat() * w
        canvas.drawRect(x, y, x + fw, y + h, paint)
        paint.shader = null

        textPaint.color = white
        textPaint.textSize = 18f
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("${ObdManager.tps.toInt()}", x + w, y - 5f, textPaint)
    }

    private fun drawMixtureBar(canvas: Canvas) {
        val x = 770f
        val y = 285f
        val w = 220f
        val h = 20f

        textPaint.color = yellow
        textPaint.textSize = 17f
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

        // Указатель смеси
        val mfrac = ((ObdManager.mixture + 1.0) / 2.0).coerceIn(0.0, 1.0).toFloat()
        val mx = x + mfrac * w
        paint.color = Color.WHITE
        canvas.drawRect(mx - 2f, y - 4f, mx + 2f, y + h + 4f, paint)

        textPaint.color = Color.parseColor("#CCCCCC")
        textPaint.textSize = 13f
        canvas.drawText("Бедная", x, y + h + 18f, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Богатая", x + w, y + h + 18f, textPaint)
    }

    private fun drawMiniGauge(
        canvas: Canvas,
        cx: Float, cy: Float, r: Float,
        minV: Float, maxV: Float, value: Float,
        title: String
    ) {
        textPaint.color = yellow
        textPaint.textSize = 16f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(title, cx, cy - r - 14f, textPaint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111111")
        canvas.drawRect(cx - r, cy - r, cx + r, cy + r, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#666666")
        paint.strokeWidth = 2f
        canvas.drawRect(cx - r, cy - r, cx + r, cy + r, paint)

        val startAngle = 150f
        val sweep = 240f

        // Деления
        for (i in 0..6) {
            val f = i / 6f
            val ang = Math.toRadians((startAngle + f * sweep).toDouble())
            val x1 = cx + cos(ang).toFloat() * (r - 10f)
            val y1 = cy + sin(ang).toFloat() * (r - 10f)
            val x2 = cx + cos(ang).toFloat() * (r - 20f)
            val y2 = cy + sin(ang).toFloat() * (r - 20f)
            thinPaint.color = Color.parseColor("#80DEEA")
            thinPaint.strokeWidth = 2.5f
            canvas.drawLine(x1, y1, x2, y2, thinPaint)

            val labelV = minV + (maxV - minV) * f
            textPaint.color = Color.parseColor("#CCCCCC")
            textPaint.textSize = 12f
            val lx = cx + cos(ang).toFloat() * (r - 34f)
            val ly = cy + sin(ang).toFloat() * (r - 34f) + 4f
            canvas.drawText(labelV.toInt().toString(), lx, ly, textPaint)
        }

        // Стрелка
        val clamped = value.coerceIn(minV, maxV)
        val frac = (clamped - minV) / (maxV - minV)
        val ang = Math.toRadians((startAngle + frac * sweep).toDouble())
        val nx = cx + cos(ang).toFloat() * (r - 24f)
        val ny = cy + sin(ang).toFloat() * (r - 24f)
        paint.style = Paint.Style.STROKE
        paint.color = red
        paint.strokeWidth = 3f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx, cy, nx, ny, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#555555")
        canvas.drawCircle(cx, cy, 6f, paint)

        // Значение
        textPaint.color = white
        textPaint.textSize = 16f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(String.format(Locale.US, "%.0f", value), cx, cy + r - 8f, textPaint)
    }

    // Обработка нажатия "Обнулить"
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val bx = (event.x - offX) / scale
            val by = (event.y - offY) / scale
            if (resetBtnRect.contains(bx, by)) {
                ObdManager.resetStats(context)
                ObdManager.resetAccel()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

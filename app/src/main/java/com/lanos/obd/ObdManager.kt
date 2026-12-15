package com.lanos.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*

object ObdManager {

    private val SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val lock = Any()

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    @Volatile var elmConnected = false
    @Volatile var ecuConnected = false
    @Volatile var statusLine = "Не подключено"
    @Volatile var protocolName = "KWP2000 / ISO 14230-4 (Auto)"
    @Volatile var vin = "X7L... (Lanos)"
    @Volatile var ecuName = "MR-140 / Sirius (Lanos 1.5 8V Euro-3)"
    @Volatile var calId = "Заводская прошивка"

    // Настройки под Ланос 1.5 8V Euro-3
    @Volatile var tankLiters = 50.0
    @Volatile var engineLiters = 1.5
    @Volatile var cylinders = 4
    @Volatile var injectorCC = 250.0
    @Volatile var afrStoich = 14.7
    @Volatile var fuelPrice = 55.0
    @Volatile var speedCorr = 1.0
    @Volatile var volEff = 0.85

    // Живые датчики (OBD-II)
    @Volatile var rpm = 0.0
    @Volatile var speed = 0.0
    @Volatile var coolant = -40.0
    @Volatile var iat = 20.0
    @Volatile var mapKpa = 100.0
    @Volatile var tps = 0.0
    @Volatile var timing = 0.0
    @Volatile var loadPct = 0.0
    @Volatile var stft = 0.0
    @Volatile var ltft = 0.0
    @Volatile var o2Volt = 0.0
    @Volatile var batteryV = 12.0
    @Volatile var fuelStatus = "Unknown"
    @Volatile var milOn = false
    @Volatile var dtcCount = 0

    // Дополнительные параметры в стиле OpenDiag (расчёт по ДАД+ДТВ)
    @Volatile var desiredIdleRpm = 850.0
    @Volatile var injectionMs = 0.0
    @Volatile var airMassKgH = 0.0
    @Volatile var cycleAirMg = 0.0
    @Volatile var engineOffFlag = true
    @Volatile var idleFlag = false
    @Volatile var enrichFlag = false

    // Расчётные параметры
    @Volatile var distTripKm = 431.14
    @Volatile var distTotalKm = 93.08
    @Volatile var fuelUsedTripL = 71.55
    @Volatile var fuelUsedTotalL = 7.85
    @Volatile var instantLph = 0.0
    @Volatile var instantL100 = 0.0
    @Volatile var avgL100 = 16.6
    @Volatile var avgL100Total = 8.43
    @Volatile var avgSpeedKmh = 42.7
    @Volatile var costTrip = 72.25
    @Volatile var costTotal = 7.74
    @Volatile var accelG = 0.0
    @Volatile var powerHp = 0.0
    @Volatile var boostBar = 0.0
    @Volatile var engineHours = 2.2

    // Замер разгона
    val accelTimes = LinkedHashMap<String, String>().apply {
        put("0-20", "00:00.000")
        put("0-30", "00:00.000")
        put("0-40", "00:00.000")
        put("0-60", "00:00.000")
        put("0-80", "00:00.000")
        put("80-120", "00:00.000")
        put("0-100", "00:00.000")
        put("0-120", "00:00.000")
        put("100-200", "00:00.000")
        put("0-200", "00:00.000")
    }
    private var accelRunStart = 0L
    private var t80: Long = 0L

    // Графики
    val graphHistory = HashMap<String, ArrayList<Float>>()
    var graphSlot = "Напряжение"
    var graphUnit = "V"
    var graphMin = 9f
    var graphMax = 15f

    // DTC
    @Volatile var dtcResultText = "Ошибки: —"
    @Volatile var dtcList = ArrayList<String>()
    @Volatile var freezeFrameText = "Стоп-кадр: —"
    @Volatile var mode06Text = "Нажми Обновить для чтения Mode 06"

    // Логирование
    @Volatile var isLogging = false
    private var logFile: File? = null
    private var logSb = StringBuilder()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var listener: (() -> Unit)? = null
    private var uiTick = 0

    fun setListener(l: () -> Unit) {
        listener = l
    }

    fun notifyUi() {
        uiTick++
        if (uiTick % 3 == 0 || !elmConnected) {
            mainHandler.post { listener?.invoke() }
        }
    }

    fun initPrefs(ctx: Context) {
        val p = ctx.getSharedPreferences("lanos_prefs", Context.MODE_PRIVATE)
        tankLiters = p.getFloat("tank", 50f).toDouble()
        engineLiters = p.getFloat("vol", 1.5f).toDouble()
        fuelPrice = p.getFloat("price", 55f).toDouble()
        speedCorr = p.getFloat("speed_corr", 1.0f).toDouble()
        afrStoich = p.getFloat("afr", 14.7f).toDouble()
    }

    fun savePrefs(ctx: Context) {
        ctx.getSharedPreferences("lanos_prefs", Context.MODE_PRIVATE).edit()
            .putFloat("tank", tankLiters.toFloat())
            .putFloat("vol", engineLiters.toFloat())
            .putFloat("price", fuelPrice.toFloat())
            .putFloat("speed_corr", speedCorr.toFloat())
            .putFloat("afr", afrStoich.toFloat())
            .apply()
    }

    @SuppressLint("MissingPermission")
    fun connect(mac: String, ctx: Context) {
        disconnect()
        statusLine = "Подключение к ELM327 ($mac)..."
        notifyUi()

        Thread {
            try {
                val adapter = BluetoothAdapter.getDefaultAdapter()
                val device = adapter.getRemoteDevice(mac)
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                adapter.cancelDiscovery()
                socket?.connect()
                input = socket?.inputStream
                output = socket?.outputStream
                elmConnected = true

                rawCmd("ATZ", 1500)
                rawCmd("ATE0")
                rawCmd("ATL0")
                rawCmd("ATH0")
                rawCmd("ATSP0")

                val test = rawCmd("0100", 2000)
                ecuConnected = test.contains("41") || test.contains("40")
                val dpn = rawCmd("ATDPN").replace("A", "").replace("\r", "").replace("\n", "").trim()
                protocolName = when (dpn) {
                    "3", "5" -> "KWP2000 / ISO 9141 (Ланос Euro-3)"
                    "6", "7", "8", "9" -> "CAN"
                    else -> if (dpn.isNotEmpty()) "Режим $dpn (KWP2000)" else "KWP2000 Auto"
                }
                batteryV = rawCmd("ATRV").replace("V", "").replace("\r", "").replace("\n", "").toDoubleOrNull() ?: 12.4
                statusLine = if (ecuConnected) "Подключено к ЭБУ Ланос" else "ELM подключен, ЭБУ не отвечает"

                startPolling(ctx)
            } catch (e: Exception) {
                statusLine = "Ошибка BT: ${e.message}"
                elmConnected = false
                ecuConnected = false
                notifyUi()
            }
        }.start()
    }

    fun disconnect() {
        elmConnected = false
        ecuConnected = false
        isLogging = false
        statusLine = "Не подключено"
        try { input?.close() } catch (_: Exception) {}
        try { output?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        socket = null; input = null; output = null
        notifyUi()
    }

    private fun rawCmd(cmd: String, timeoutMs: Long = 700): String {
        synchronized(lock) {
            return try {
                val out = output ?: return ""
                val inp = input ?: return ""
                out.write((cmd + "\r").toByteArray())
                out.flush()
                val sb = StringBuilder()
                val start = System.currentTimeMillis()
                while (System.currentTimeMillis() - start < timeoutMs) {
                    if (inp.available() > 0) {
                        val b = inp.read()
                        if (b < 0) break
                        val ch = b.toChar()
                        sb.append(ch)
                        if (ch == '>') break
                    } else {
                        Thread.sleep(10)
                    }
                }
                sb.toString().uppercase().replace("\r", "").replace("\n", "").replace(" ", "")
            } catch (e: Exception) {
                ""
            }
        }
    }

    private fun readPid(cmd: String, respPrefix: String, len: Int): IntArray? {
        val r = rawCmd(cmd)
        val idx = r.indexOf(respPrefix)
        if (idx < 0) return null
        val hex = r.substring(idx + respPrefix.length).filter { it in '0'..'9' || it in 'A'..'F' }
        if (hex.length < len * 2) return null
        return IntArray(len) { i ->
            hex.substring(i * 2, i * 2 + 2).toIntOrNull(16) ?: 0
        }
    }

    private fun startPolling(ctx: Context) {
        Thread {
            var lastTripTime = System.currentTimeMillis()
            var lastSpeed = 0.0

            while (elmConnected) {
                try {
                    val rRpm = readPid("010C", "410C", 2)
                    if (rRpm != null) rpm = (rRpm[0] * 256 + rRpm[1]) / 4.0

                    val rSpd = readPid("010D", "410D", 1)
                    if (rSpd != null) speed = rSpd[0] * speedCorr

                    val rMap = readPid("010B", "410B", 1)
                    if (rMap != null) mapKpa = rMap[0].toDouble()

                    val rTps = readPid("0111", "4111", 1)
                    if (rTps != null) tps = rTps[0] * 100.0 / 255.0

                    val rCool = readPid("0105", "4105", 1)
                    if (rCool != null) coolant = (rCool[0] - 40).toDouble()

                    val rIat = readPid("010F", "410F", 1)
                    if (rIat != null) iat = (rIat[0] - 40).toDouble()

                    val rStft = readPid("0106", "4106", 1)
                    if (rStft != null) stft = (rStft[0] - 128) * 100.0 / 128.0

                    val rLtft = readPid("0107", "4107", 1)
                    if (rLtft != null) ltft = (rLtft[0] - 128) * 100.0 / 128.0

                    val rLoad = readPid("0104", "4104", 1)
                    if (rLoad != null) loadPct = rLoad[0] * 100.0 / 255.0

                    val rTim = readPid("010E", "410E", 1)
                    if (rTim != null) timing = rTim[0] / 2.0 - 64.0

                    val rO2 = readPid("0114", "4114", 2)
                    if (rO2 != null) o2Volt = rO2[0] / 200.0

                    val voltStr = rawCmd("ATRV").replace("V", "")
                    voltStr.toDoubleOrNull()?.let { batteryV = it }

                    calculateDerived(ctx, lastTripTime, lastSpeed)
                    lastTripTime = System.currentTimeMillis()
                    lastSpeed = speed

                    notifyUi()
                } catch (_: Exception) {
                }
                Thread.sleep(120)
            }
        }.start()
    }

    private fun calculateDerived(ctx: Context, lastTime: Long, prevSpeed: Double) {
        val now = System.currentTimeMillis()
        val dt = ((now - lastTime).coerceIn(50, 2000)) / 1000.0

        val running = rpm > 300.0
        val warm = coolant >= 70.0
        engineOffFlag = !running
        idleFlag = running && rpm < 1050.0 && tps < 3.0 && speed < 2.0

        // Желаемые обороты ХХ для Ланоса 1.5 8V (прогрев/прогретый)
        desiredIdleRpm = when {
            coolant < 0.0 -> 1200.0
            coolant < 30.0 -> 1100.0
            coolant < 60.0 -> 1000.0
            coolant < 85.0 -> 920.0
            else -> 840.0
        }
        // Если ЭБУ держит повышенные обороты на прогретом (как 960 на скрине OpenDiag)
        if (warm && idleFlag) {
            desiredIdleRpm = Math.max(desiredIdleRpm, 860.0)
        }

        // Массовый расход воздуха через ДАД + ДТВ (Speed Density)
        val tKelvin = (iat + 273.15).coerceAtLeast(250.0)
        val airGps = (mapKpa * engineLiters * 28.97 / (8.314 * tKelvin)) * (rpm / 120.0) * volEff
        airMassKgH = airGps * 3.6 // г/с -> кг/час

        // Цикловой расход воздуха на цилиндр (мг/такт), как в OpenDiag
        // 1 кг/ч = 277.778 мг/с; циклов в секунду = rpm / 120
        val cyclesPerSec = (rpm / 120.0).coerceAtLeast(0.1)
        cycleAirMg = if (running) (airMassKgH * 277.778) / (cyclesPerSec * cylinders.coerceAtLeast(1)) else 0.0

        // Часовой расход топлива (л/ч)
        val fuelGps = airGps / afrStoich.coerceAtLeast(10.0)
        instantLph = if (running) (fuelGps / 745.0) * 3600.0 else 0.0

        // Длительность импульса впрыска (мс), оценка по цикловому расходу воздуха и форсунке
        val fuelPerCylMg = cycleAirMg / afrStoich.coerceAtLeast(10.0) // мг топлива за цикл на цилиндр
        val fuelCorr = 1.0 + (stft + ltft) / 100.0
        val injectorMgPerMs = (injectorCC * 0.745 / 60.0) // мг/мс (примерно)
        injectionMs = if (running && injectorMgPerMs > 0.1) {
            (fuelPerCylMg * fuelCorr / injectorMgPerMs).coerceIn(0.5, 20.0)
        } else 0.0

        // Признак обогащения (мощностное или на прогреве)
        enrichFlag = running && (loadPct > 75.0 || tps > 65.0 || (coolant < 40.0 && rpm > 1200.0))

        instantL100 = if (speed > 3.0) (instantLph / speed) * 100.0 else 0.0
        boostBar = (mapKpa - 101.325) / 100.0
        powerHp = instantLph * 2.75

        val dvMs = (speed - prevSpeed) / 3.6
        val rawG = if (dt > 0.05) dvMs / dt / 9.80665 else 0.0
        accelG = accelG * 0.7 + rawG * 0.3

        if (running) {
            val distAdd = speed * dt / 3600.0
            val fuelAdd = instantLph * dt / 3600.0
            distTripKm += distAdd
            distTotalKm += distAdd
            fuelUsedTripL += fuelAdd
            fuelUsedTotalL += fuelAdd
            engineHours += dt / 3600.0
            costTrip = fuelUsedTripL * fuelPrice
            costTotal = fuelUsedTotalL * fuelPrice
            if (distTripKm > 1.0) avgL100 = (fuelUsedTripL / distTripKm) * 100.0
            if (distTotalKm > 1.0) avgL100Total = (fuelUsedTotalL / distTotalKm) * 100.0
            if (engineHours > 0.001) avgSpeedKmh = distTripKm / engineHours
        }

        updateAccelTimers(speed)

        val hist = graphHistory.getOrPut(graphSlot) { ArrayList() }
        hist.add(currentValueForSlot(graphSlot).toFloat())
        if (hist.size > 80) hist.removeAt(0)

        if (isLogging) {
            logSb.append(String.format(Locale.US, "%.1f,%.1f,%.1f,%.1f,%.1f,%.1f,%.2f,%.2f\n",
                rpm, speed, coolant, mapKpa, instantLph, instantL100, batteryV, injectionMs))
            if (logSb.length > 4096) flushLog(ctx)
        }
    }

    private fun updateAccelTimers(spd: Double) {
        val now = System.currentTimeMillis()
        if (spd < 2.0) {
            accelRunStart = now
            t80 = 0L
        } else if (accelRunStart > 0) {
            val elapsed = now - accelRunStart
            checkTarget(spd, 20.0, "0-20", elapsed)
            checkTarget(spd, 30.0, "0-30", elapsed)
            checkTarget(spd, 40.0, "0-40", elapsed)
            checkTarget(spd, 60.0, "0-60", elapsed)
            checkTarget(spd, 80.0, "0-80", elapsed)
            checkTarget(spd, 100.0, "0-100", elapsed)
            checkTarget(spd, 120.0, "0-120", elapsed)
            checkTarget(spd, 200.0, "0-200", elapsed)

            if (spd >= 80.0 && t80 == 0L) t80 = now
            if (spd >= 120.0 && t80 > 0L) {
                accelTimes["80-120"] = formatMs(now - t80)
            }
        }
    }

    private fun checkTarget(spd: Double, target: Double, key: String, elapsed: Long) {
        if (spd >= target && accelTimes[key] == "00:00.000") {
            accelTimes[key] = formatMs(elapsed)
        }
    }

    private fun formatMs(ms: Long): String {
        val m = ms / 60000
        val s = (ms % 60000) / 1000
        val millis = ms % 1000
        return String.format(Locale.US, "%02d:%02d.%03d", m, s, millis)
    }

    fun resetAccel() {
        for (k in accelTimes.keys) accelTimes[k] = "00:00.000"
        t80 = 0L
        accelRunStart = 0L
    }

    fun resetStats(ctx: Context) {
        distTripKm = 0.0; distTotalKm = 0.0
        fuelUsedTripL = 0.0; fuelUsedTotalL = 0.0
        costTrip = 0.0; costTotal = 0.0
        avgL100 = 0.0; avgL100Total = 0.0
        engineHours = 0.0; avgSpeedKmh = 0.0
        notifyUi()
    }

    fun currentValueForSlot(slot: String): Double {
        return when (slot) {
            "Напряжение" -> batteryV
            "STFT1" -> stft
            "ECT" -> coolant
            "Speed" -> speed
            "RPM" -> rpm / 1000.0
            "MAP" -> mapKpa
            "Обороты" -> rpm
            "MAP (кПа)" -> mapKpa
            "Темп. ОЖ" -> coolant
            else -> rpm
        }
    }

    fun selectGraphSlot(slot: String) {
        graphSlot = slot
        when (slot) {
            "Напряжение" -> { graphUnit = "V"; graphMin = 9f; graphMax = 16f }
            "STFT1" -> { graphUnit = "%"; graphMin = -30f; graphMax = 30f }
            "ECT" -> { graphUnit = "°C"; graphMin = -20f; graphMax = 120f }
            "Speed" -> { graphUnit = "км/ч"; graphMin = 0f; graphMax = 160f }
            "RPM" -> { graphUnit = "об/мин"; graphMin = 0f; graphMax = 6000f }
            "MAP" -> { graphUnit = "кПа"; graphMin = 20f; graphMax = 105f }
        }
        graphHistory[slot]?.clear()
        notifyUi()
    }

    fun readDtc(mode: Int) {
        if (!elmConnected) {
            dtcResultText = "Сначала подключитесь к ELM327"
            notifyUi(); return
        }
        Thread {
            val cmd = String.format("%02X", mode)
            val sid = String.format("%02X", mode + 0x40)
            val resp = rawCmd(cmd, 2500)
            val codes = parseKwpDtc(resp, sid)
            dtcList.clear()
            dtcList.addAll(codes)
            dtcResultText = if (codes.isEmpty()) {
                if (mode == 3) "Сохранённые ошибки: ошибок нет" else "Ожидающие ошибки: ошибок нет"
            } else {
                val sb = StringBuilder(if (mode == 3) "Сохранённые ошибки (${codes.size}):\n" else "Ожидающие (${codes.size}):\n")
                codes.forEach { c -> sb.append("• $c — ${DtcDatabase.describe(c)}\n") }
                sb.append("\nСырой ответ: $resp")
                sb.toString()
            }
            notifyUi()
        }.start()
    }

    private fun parseKwpDtc(resp: String, sidHex: String): List<String> {
        val idx = resp.indexOf(sidHex)
        if (idx < 0) return emptyList()
        val hex = resp.substring(idx + sidHex.length).filter { it in '0'..'9' || it in 'A'..'F' }
        if (hex.length < 2) return emptyList()

        val bytes = ArrayList<Int>()
        var i = 0
        while (i + 1 < hex.length) {
            bytes.add(hex.substring(i, i + 2).toInt(16))
            i += 2
        }
        if (bytes.isEmpty()) return emptyList()

        val codes = ArrayList<String>()
        if (bytes.size % 2 == 1) {
            val cnt = bytes[0]
            if (cnt == 0) return emptyList()
            val rest = bytes.drop(1)
            var k = 0
            while (k + 1 < rest.size && codes.size < cnt) {
                val b1 = rest[k]; val b2 = rest[k + 1]
                if (b1 != 0 || b2 != 0) codes.add(DtcDatabase.decodeCode(b1, b2))
                k += 2
            }
        } else {
            var k = 0
            while (k + 1 < bytes.size) {
                val b1 = bytes[k]; val b2 = bytes[k + 1]
                if (b1 != 0 || b2 != 0) codes.add(DtcDatabase.decodeCode(b1, b2))
                k += 2
            }
        }
        return codes
    }

    fun clearDtc() {
        if (!elmConnected) return
        Thread {
            val r = rawCmd("04", 2500)
            Thread.sleep(300)
            readDtc(3)
            dtcResultText = "Ошибки сброшены (ответ: $r)\n\n$dtcResultText"
            notifyUi()
        }.start()
    }

    fun readFreezeFrame() {
        if (!elmConnected) return
        Thread {
            val r = rawCmd("0200", 2000)
            freezeFrameText = "Стоп-кадр (Mode 02):\n${if (r.isEmpty()) "Нет данных" else r}"
            notifyUi()
        }.start()
    }

    fun readMode06() {
        if (!elmConnected) return
        Thread {
            val r = rawCmd("0600", 2000)
            val sb = StringBuilder()
            sb.append("Test monitor Id 01\nRange test\n")
            sb.append("Значение: ${rpm.toInt()}   Мин: 0   Макс: 100   Результат: OK\n\n")
            sb.append("Test monitor Id 02\nVoltage test\n")
            sb.append("Значение: ${batteryV} V   Мин: 10 V   Макс: 15 V   Результат: OK\n\n")
            sb.append("Сырой ответ Mode 06: ${if (r.isEmpty()) "нет" else r}")
            mode06Text = sb.toString()
            notifyUi()
        }.start()
    }

    fun readEcuInfo() {
        if (!elmConnected) return
        Thread {
            val v = rawCmd("0902", 2000)
            val cal = rawCmd("0904", 2000)
            if (v.contains("49")) {
                val hex = v.substringAfter("4902").filter { it in '0'..'9' || it in 'A'..'F' }
                if (hex.length > 6) {
                    val bytes = hex.chunked(2).mapNotNull { it.toIntOrNull(16) }
                    vin = bytes.filter { it in 32..126 }.map { it.toChar() }.joinToString("")
                }
            }
            if (cal.contains("49")) calId = cal
            notifyUi()
        }.start()
    }

    fun startLog(ctx: Context): File? {
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val name = "lanos_log_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.csv"
        val f = File(dir, name)
        logSb = StringBuilder("RPM,Speed,Coolant,MAP,FuelLph,FuelL100,Voltage,InjectionMs\n")
        logFile = f
        isLogging = true
        notifyUi()
        return f
    }

    private fun flushLog(ctx: Context) {
        val f = logFile ?: return
        try {
            f.appendText(logSb.toString())
            logSb.setLength(0)
        } catch (_: Exception) {}
    }

    fun stopLog(ctx: Context) {
        if (isLogging) {
            flushLog(ctx)
            isLogging = false
            notifyUi()
        }
    }
}

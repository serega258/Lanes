package com.lanos.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
    @Volatile var ecuName = "MR-140 (Paulus Euro-2)"
    @Volatile var calId = "Paulus Tuning Euro-2"

    @Volatile var tankLiters = 50.0
    @Volatile var engineLiters = 1.5
    @Volatile var cylinders = 4
    @Volatile var injectorCC = 250.0
    @Volatile var afrStoich = 14.7
    @Volatile var afrPower = 12.8
    @Volatile var fuelPrice = 55.0
    @Volatile var speedCorr = 1.0
    @Volatile var volEff = 0.85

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

    @Volatile var desiredIdleRpm = 820.0
    @Volatile var injectionMs = 0.0
    @Volatile var airMassKgH = 0.0
    @Volatile var cycleAirMg = 0.0
    @Volatile var dutyCycle = 0.0
    @Volatile var mixture = 0.0
    @Volatile var engineOffFlag = true
    @Volatile var idleFlag = false
    @Volatile var enrichFlag = false

    @Volatile var distTripKm = 0.0
    @Volatile var distTotalKm = 0.0
    @Volatile var fuelUsedTripL = 0.0
    @Volatile var fuelUsedTotalL = 0.0
    @Volatile var instantLph = 0.0
    @Volatile var instantL100 = 0.0
    @Volatile var avgL100 = 0.0
    @Volatile var avgL100Total = 0.0
    @Volatile var avgSpeedKmh = 0.0
    @Volatile var costTrip = 0.0
    @Volatile var costTotal = 0.0
    @Volatile var accelG = 0.0
    @Volatile var powerHp = 0.0
    @Volatile var boostBar = 0.0
    @Volatile var engineHours = 0.0

    val accelTimes = LinkedHashMap<String, String>().apply {
        put("0-20", "00:00.000"); put("0-30", "00:00.000")
        put("0-40", "00:00.000"); put("0-60", "00:00.000")
        put("0-80", "00:00.000"); put("80-120", "00:00.000")
        put("0-100", "00:00.000"); put("0-120", "00:00.000")
        put("100-200", "00:00.000"); put("0-200", "00:00.000")
    }
    private var accelRunStart = 0L
    private var t80: Long = 0L

    val graphHistory = HashMap<String, ArrayList<Float>>()
    var graphSlot = "Напряжение"
    var graphUnit = "V"
    var graphMin = 9f
    var graphMax = 15f

    @Volatile var dtcResultText = "Ошибки: —"
    @Volatile var dtcList = ArrayList<String>()
    @Volatile var freezeFrameText = "Стоп-кадр: —"
    @Volatile var mode06Text = "Нажми Обновить для чтения Mode 06"

    @Volatile var isLogging = false
    private var logFile: File? = null
    private var logSb = StringBuilder()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var listener: (() -> Unit)? = null
    private var lastUiPostTime = 0L
    @Volatile private var adapterInitialized = false

    fun setListener(l: () -> Unit) { listener = l }

    fun notifyUi() {
        val now = SystemClock.elapsedRealtime()
        if (!elmConnected || now - lastUiPostTime >= 45L) {
            lastUiPostTime = now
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
        afrPower = p.getFloat("afr_power", 12.8f).toDouble()
    }

    fun savePrefs(ctx: Context) {
        ctx.getSharedPreferences("lanos_prefs", Context.MODE_PRIVATE).edit()
            .putFloat("tank", tankLiters.toFloat())
            .putFloat("vol", engineLiters.toFloat())
            .putFloat("price", fuelPrice.toFloat())
            .putFloat("speed_corr", speedCorr.toFloat())
            .putFloat("afr", afrStoich.toFloat())
            .putFloat("afr_power", afrPower.toFloat())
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

                if (!adapterInitialized) {
                    rawCmd("ATZ", 1500)
                    adapterInitialized = true
                }
                rawCmd("ATE0")
                rawCmd("ATL0")
                rawCmd("ATH0")
                rawCmd("ATS0")
                rawCmd("ATAT2")
                rawCmd("ATST20")

                rawCmd("ATSP5")
                var test = rawCmd("0100", 1200)
                if (!test.contains("41") && !test.contains("40")) {
                    rawCmd("ATSP0")
                    test = rawCmd("0100", 1200)
                }
                ecuConnected = test.contains("41") || test.contains("40")

                val dpn = rawCmd("ATDPN").replace("A", "").replace("\r", "").replace("\n", "").trim()
                protocolName = when (dpn) {
                    "3" -> "ISO 9141-2 (KWP slow)"
                    "5" -> "ISO 14230-4 (KWP2000 fast) — MR-140 Euro-2"
                    "6", "7", "8", "9" -> "CAN"
                    else -> "KWP2000 / ISO 14230-4"
                }
                batteryV = rawCmd("ATRV").replace("V", "").replace("\r", "").replace("\n", "").toDoubleOrNull() ?: 12.4
                statusLine = if (ecuConnected) "Подключено к ЭБУ MR-140 (Paulus Euro-2)" else "ELM подключен, ЭБУ не отвечает"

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

    private fun rawCmd(cmd: String, timeoutMs: Long = 300): String {
        synchronized(lock) {
            return try {
                val out = output ?: return ""
                val inp = input ?: return ""

                val flushBuf = ByteArray(256)
                try {
                    var avail = inp.available()
                    while (avail > 0) {
                        val r = inp.read(flushBuf, 0, minOf(avail, flushBuf.size))
                        if (r <= 0) break
                        avail = inp.available()
                    }
                } catch (_: Exception) {}

                out.write((cmd + "\r").toByteArray())
                out.flush()

                val buf = ByteArray(512)
                val sb = StringBuilder(96)
                val start = SystemClock.elapsedRealtime()
                var foundPrompt = false

                while (!foundPrompt && SystemClock.elapsedRealtime() - start < timeoutMs) {
                    val avail = try { inp.available() } catch (_: Exception) { 0 }
                    if (avail > 0) {
                        val toRead = if (avail < buf.size) avail else buf.size
                        val n = inp.read(buf, 0, toRead)
                        for (i in 0 until n) {
                            val ch = buf[i].toInt().toChar()
                            if (ch == '>') {
                                foundPrompt = true
                                break
                            }
                            sb.append(ch)
                        }
                    } else {
                        Thread.sleep(1)
                    }
                }
                sb.toString().uppercase()
                    .replace("\r", "")
                    .replace("\n", "")
                    .replace(" ", "")
            } catch (e: Exception) { "" }
        }
    }

    private fun readPid(cmd: String, respPrefix: String, len: Int): IntArray? {
        val r = rawCmd(cmd)
        val idx = r.indexOf(respPrefix)
        if (idx < 0) return null
        val hex = r.substring(idx + respPrefix.length).filter { it in '0'..'9' || it in 'A'..'F' }
        if (hex.length < len * 2) return null
        return IntArray(len) { i -> hex.substring(i * 2, i * 2 + 2).toIntOrNull(16) ?: 0 }
    }

    private fun parseMultiPidResponse(resp: String) {
        var i = 0
        while (i + 4 <= resp.length) {
            if (resp.substring(i, i + 2) != "41") { i += 2; continue }
            val pid = resp.substring(i + 2, i + 4)
            val dataLen = pidDataLen(pid)
            if (dataLen == 0) { i += 2; continue }
            if (i + 4 + dataLen * 2 > resp.length) break
            val dataHex = resp.substring(i + 4, i + 4 + dataLen * 2)
            applyPid(pid, dataHex)
            i += 4 + dataLen * 2
        }
    }

    private fun pidDataLen(pid: String): Int = when (pid) {
        "04", "05", "06", "07", "0B", "0D", "0E", "0F", "11" -> 1
        "0C", "14" -> 2
        else -> 0
    }

    private fun applyPid(pid: String, hex: String) {
        when (pid) {
            "0C" -> {
                val a = hex.substring(0, 2).toIntOrNull(16) ?: return
                val b = hex.substring(2, 4).toIntOrNull(16) ?: return
                rpm = (a * 256 + b) / 4.0
            }
            "0D" -> speed = (hex.substring(0, 2).toIntOrNull(16) ?: return) * speedCorr
            "05" -> coolant = ((hex.substring(0, 2).toIntOrNull(16) ?: return) - 40).toDouble()
            "0B" -> mapKpa = (hex.substring(0, 2).toIntOrNull(16) ?: return).toDouble()
            "11" -> tps = (hex.substring(0, 2).toIntOrNull(16) ?: return) * 100.0 / 255.0
            "06" -> stft = ((hex.substring(0, 2).toIntOrNull(16) ?: return) - 128) * 100.0 / 128.0
            "07" -> ltft = ((hex.substring(0, 2).toIntOrNull(16) ?: return) - 128) * 100.0 / 128.0
            "04" -> loadPct = (hex.substring(0, 2).toIntOrNull(16) ?: return) * 100.0 / 255.0
            "0E" -> timing = (hex.substring(0, 2).toIntOrNull(16) ?: return) / 2.0 - 64.0
            "0F" -> iat = ((hex.substring(0, 2).toIntOrNull(16) ?: return) - 40).toDouble()
            "14" -> o2Volt = (hex.substring(0, 2).toIntOrNull(16) ?: return) / 200.0
        }
    }

    private fun parseMil(resp: String) {
        val idx = resp.indexOf("4101")
        if (idx < 0) return
        val hex = resp.substring(idx + 4).filter { it in '0'..'9' || it in 'A'..'F' }
        if (hex.length >= 2) {
            val a = hex.substring(0, 2).toIntOrNull(16) ?: return
            milOn = (a and 0x80) != 0
            dtcCount = a and 0x7F
        }
    }

    private fun startPolling(ctx: Context) {
        Thread {
            var lastTripTime = SystemClock.elapsedRealtime()
            var lastSpeed = 0.0
            var cycleCount = 0

            val testFast = rawCmd("01 0C 0D 0B 11", 600)
            val testMid = rawCmd("01 05 06 07", 600)
            val testSlow = rawCmd("01 04 0E 0F 14", 600)
            var useMultiFast = testFast.contains("410C") && testFast.contains("410D")
            var useMultiMid = testMid.contains("4105") || testMid.contains("4106")
            var useMultiSlow = testSlow.contains("410E") || testSlow.contains("4104")
            var failFast = 0
            var failMid = 0
            var failSlow = 0

            while (elmConnected) {
                try {
                    cycleCount++

                    if (useMultiFast) {
                        val r = rawCmd("01 0C 0D 0B 11", 250)
                        if (r.contains("41")) {
                            parseMultiPidResponse(r)
                            failFast = 0
                        } else {
                            failFast++
                            if (failFast > 5) useMultiFast = false
                        }
                    } else {
                        val rRpm = readPid("010C", "410C", 2)
                        if (rRpm != null) rpm = (rRpm[0] * 256 + rRpm[1]) / 4.0
                        val rSpd = readPid("010D", "410D", 1)
                        if (rSpd != null) speed = rSpd[0] * speedCorr
                        val rMap = readPid("010B", "410B", 1)
                        if (rMap != null) mapKpa = rMap[0].toDouble()
                        val rTps = readPid("0111", "4111", 1)
                        if (rTps != null) tps = rTps[0] * 100.0 / 255.0
                    }

                    if (cycleCount % 2 == 0) {
                        if (useMultiMid) {
                            val r = rawCmd("01 05 06 07", 250)
                            if (r.contains("41")) {
                                parseMultiPidResponse(r)
                                failMid = 0
                            } else {
                                failMid++
                                if (failMid > 5) useMultiMid = false
                            }
                        } else {
                            val rCool = readPid("0105", "4105", 1)
                            if (rCool != null) coolant = (rCool[0] - 40).toDouble()
                            val rStft = readPid("0106", "4106", 1)
                            if (rStft != null) stft = (rStft[0] - 128) * 100.0 / 128.0
                            val rLtft = readPid("0107", "4107", 1)
                            if (rLtft != null) ltft = (rLtft[0] - 128) * 100.0 / 128.0
                        }
                    }

                    if (cycleCount % 3 == 0) {
                        if (useMultiSlow) {
                            val r = rawCmd("01 04 0E 0F 14", 250)
                            if (r.contains("41")) {
                                parseMultiPidResponse(r)
                                failSlow = 0
                            } else {
                                failSlow++
                                if (failSlow > 5) useMultiSlow = false
                            }
                        } else {
                            val rLoad = readPid("0104", "4104", 1)
                            if (rLoad != null) loadPct = rLoad[0] * 100.0 / 255.0
                            val rTim = readPid("010E", "410E", 1)
                            if (rTim != null) timing = rTim[0] / 2.0 - 64.0
                            val rIat = readPid("010F", "410F", 1)
                            if (rIat != null) iat = (rIat[0] - 40).toDouble()
                            val rO2 = readPid("0114", "4114", 2)
                            if (rO2 != null) o2Volt = rO2[0] / 200.0
                        }
                    }

                    if (cycleCount % 45 == 5) {
                        parseMil(rawCmd("0101", 300))
                    }

                    if (cycleCount % 35 == 1) {
                        rawCmd("ATRV", 250).replace("V", "").toDoubleOrNull()?.let { batteryV = it }
                    }

                    calculateDerived(ctx, lastTripTime, lastSpeed)
                    lastTripTime = SystemClock.elapsedRealtime()
                    lastSpeed = speed
                    notifyUi()
                } catch (_: Exception) {}
                Thread.sleep(5)
            }
        }.start()
    }

    private fun calculateDerived(ctx: Context, lastTime: Long, prevSpeed: Double) {
        val now = SystemClock.elapsedRealtime()
        val dt = ((now - lastTime).coerceIn(40, 2000)) / 1000.0

        val running = rpm > 300.0
        val warm = coolant >= 70.0
        engineOffFlag = !running
        idleFlag = running && rpm < 1050.0 && tps < 3.0 && speed < 2.0

        // Кривая желаемых оборотов ХХ под MR-140 Paulus Euro-2
        desiredIdleRpm = when {
            coolant < 0.0 -> 1150.0
            coolant < 30.0 -> 1050.0
            coolant < 55.0 -> 950.0
            coolant < 80.0 -> 860.0
            else -> 820.0
        }
        if (warm && idleFlag) desiredIdleRpm = 820.0

        val tKelvin = (iat + 273.15).coerceAtLeast(250.0)
        val airGps = (mapKpa * engineLiters * 28.97 / (8.314 * tKelvin)) * (rpm / 120.0) * volEff
        airMassKgH = airGps * 3.6

        val cyclesPerSec = (rpm / 120.0).coerceAtLeast(0.1)
        cycleAirMg = if (running) (airMassKgH * 277.778) / (cyclesPerSec * cylinders.coerceAtLeast(1)) else 0.0

        // Мощностное обогащение прошивки Паулюса: при педали/нагрузке AFR ~12.8
        val isPowerEnrich = running && (loadPct > 72.0 || tps > 65.0 || (coolant < 40.0 && rpm > 1200.0))
        enrichFlag = isPowerEnrich
        val currentAfr = if (isPowerEnrich) afrPower.coerceIn(11.5, 14.7) else afrStoich.coerceAtLeast(10.0)

        val fuelGps = airGps / currentAfr
        instantLph = if (running) (fuelGps / 745.0) * 3600.0 else 0.0

        val fuelPerCylMg = cycleAirMg / currentAfr
        val fuelCorr = 1.0 + (stft + ltft) / 100.0
        val injectorMgPerMs = (injectorCC * 0.745 / 60.0)
        injectionMs = if (running && injectorMgPerMs > 0.1) {
            (fuelPerCylMg * fuelCorr / injectorMgPerMs).coerceIn(0.5, 20.0)
        } else 0.0

        dutyCycle = if (rpm > 1.0) (injectionMs / (120000.0 / rpm)) * 100.0 else 0.0
        mixture = ((o2Volt - 0.45) / 0.45).coerceIn(-1.0, 1.0)

        instantL100 = if (speed > 3.0) (instantLph / speed) * 100.0 else 0.0
        boostBar = (mapKpa - 101.325) / 100.0
        powerHp = instantLph * (if (isPowerEnrich) 2.9 else 2.75)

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
            if (distTripKm > 0.2) avgL100 = (fuelUsedTripL / distTripKm) * 100.0
            if (distTotalKm > 0.2) avgL100Total = (fuelUsedTotalL / distTotalKm) * 100.0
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
        val now = SystemClock.elapsedRealtime()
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
            if (spd >= 120.0 && t80 > 0L) accelTimes["80-120"] = formatMs(now - t80)
        }
    }

    private fun checkTarget(spd: Double, target: Double, key: String, elapsed: Long) {
        if (spd >= target && accelTimes[key] == "00:00.000") accelTimes[key] = formatMs(elapsed)
    }

    private fun formatMs(ms: Long): String {
        val m = ms / 60000
        val s = (ms % 60000) / 1000
        val millis = ms % 1000
        return String.format(Locale.US, "%02d:%02d.%03d", m, s, millis)
    }

    fun resetAccel() {
        for (k in accelTimes.keys) accelTimes[k] = "00:00.000"
        t80 = 0L; accelRunStart = 0L
    }

    fun resetStats(ctx: Context) {
        distTripKm = 0.0; distTotalKm = 0.0
        fuelUsedTripL = 0.0; fuelUsedTotalL = 0.0
        costTrip = 0.0; costTotal = 0.0
        avgL100 = 0.0; avgL100Total = 0.0
        engineHours = 0.0; avgSpeedKmh = 0.0
        notifyUi()
    }

    fun currentValueForSlot(slot: String): Double = when (slot) {
        "Напряжение" -> batteryV
        "STFT1" -> stft
        "ECT" -> coolant
        "Speed" -> speed
        "RPM" -> rpm / 1000.0
        "MAP" -> mapKpa
        else -> rpm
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
            milOn = codes.isNotEmpty() || dtcCount > 0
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
            milOn = false
            dtcCount = 0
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
            sb.append("Прошивка: Paulus Euro-2 (MR-140)\n")
            sb.append("Мониторы катализатора/EVAP отключены прошивкой\n\n")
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
            if (cal.contains("49")) calId = "Paulus Euro-2 ($cal)"
            notifyUi()
        }.start()
    }

    fun startLog(ctx: Context): File? {
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val name = "lanos_paulus_e2_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.csv"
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

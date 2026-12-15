package com.lanos.obd

import java.util.Locale

data class LanosParamRow(
    val title: String,
    val value: String,
    val isAlert: Boolean
)

object LanosDiagnostics {

    // Нормы и пределы для Chevrolet Lanos 1.5 8V Euro-3 (MR-140 / Sirius)
    fun buildParams(): List<LanosParamRow> {
        val rows = ArrayList<LanosParamRow>()
        val warm = ObdManager.coolant >= 70.0
        val running = ObdManager.rpm > 300.0
        val idle = running && ObdManager.rpm < 1050.0 && ObdManager.tps < 3.0 && ObdManager.speed < 2.0

        // 1. Обороты двигателя
        val rpmAlert = running && (ObdManager.rpm < 650.0 || ObdManager.rpm > 6000.0)
        rows.add(LanosParamRow("Обороты двигателя (об/мин)", "${ObdManager.rpm.toInt()}", rpmAlert))

        // 2. Желаемые обороты холостого хода (расчёт по температуре ОЖ)
        val desiredIdle = ObdManager.desiredIdleRpm
        // При прогретом двигателе норма 800-880; если 960+ — красным (как на скрине OpenDiag)
        val desiredAlert = warm && (desiredIdle > 900.0 || desiredIdle < 760.0)
        rows.add(LanosParamRow("Желаемые обороты холостого хода (об/мин)", String.format(Locale.US, "%.0f", desiredIdle), desiredAlert))

        // 3. Угол опережения зажигания
        val timingAlert = running && (ObdManager.timing < -10.0 || ObdManager.timing > 45.0)
        rows.add(LanosParamRow("Угол опережения зажигания (°ПКВ)", String.format(Locale.US, "%.1f", ObdManager.timing), timingAlert))

        // 4. Скорость автомобиля
        rows.add(LanosParamRow("Скорость автомобиля (км/час)", "${ObdManager.speed.toInt()}", ObdManager.speed > 180.0))

        // 5. Напряжение бортсети
        val voltAlert = (running && (ObdManager.batteryV < 12.5 || ObdManager.batteryV > 15.0)) || ObdManager.batteryV < 10.5
        rows.add(LanosParamRow("Напряжение бортсети (В)", String.format(Locale.US, "%.1f", ObdManager.batteryV), voltAlert))

        // 6. Температура ОЖ
        val coolAlert = ObdManager.coolant > 105.0 || (warm && ObdManager.coolant < 75.0)
        rows.add(LanosParamRow("Температура охлаждающей жидкости (°C)", "${ObdManager.coolant.toInt()}", coolAlert))

        // 7. Температура впуска (ДТВ)
        val iatAlert = ObdManager.iat > 55.0 || ObdManager.iat < -35.0
        rows.add(LanosParamRow("Температура всасываемого воздуха (°C)", "${ObdManager.iat.toInt()}", iatAlert))

        // 8. Давление во впускном коллекторе (ДАД)
        val mapAlert = idle && warm && (ObdManager.mapKpa > 50.0 || ObdManager.mapKpa < 22.0) || ObdManager.mapKpa > 103.0
        rows.add(LanosParamRow("Давление во впуске MAP (кПа)", "${ObdManager.mapKpa.toInt()}", mapAlert))

        // 9. Длительность импульса впрыска (мсек)
        val injAlert = running && ObdManager.injectionMs > 3.4
        rows.add(LanosParamRow("Длительность импульса впрыска (мсек)", String.format(Locale.US, "%.2f", ObdManager.injectionMs), injAlert))

        // 10. Массовый расход воздуха (кг/час)
        val airAlert = running && idle && ObdManager.airMassKgH > 10.2
        rows.add(LanosParamRow("Массовый расход воздуха (кг/час)", String.format(Locale.US, "%.1f", ObdManager.airMassKgH), airAlert))

        // 11. Цикловой расход воздуха (мг/такт)
        val cycleAirAlert = running && idle && ObdManager.cycleAirMg > 84.0
        rows.add(LanosParamRow("Цикловой расход воздуха (мг/такт)", String.format(Locale.US, "%.2f", ObdManager.cycleAirMg), cycleAirAlert))

        // 12. Часовой расход топлива (л/час)
        val lphAlert = ObdManager.instantLph > 1.4 && idle
        rows.add(LanosParamRow("Часовой расход топлива (л/час)", String.format(Locale.US, "%.2f", ObdManager.instantLph), lphAlert))

        // 13. Путевой расход топлива (л/100км)
        val pathFuel = if (ObdManager.speed < 5.0) "—" else String.format(Locale.US, "%.1f", ObdManager.instantL100)
        val pathAlert = ObdManager.speed >= 5.0 && ObdManager.instantL100 > 18.0
        rows.add(LanosParamRow("Путевой расход топлива (л/100км)", pathFuel, pathAlert))

        // 14. Кратковременная коррекция STFT
        val stftAlert = ObdManager.stft < -15.0 || ObdManager.stft > 15.0
        rows.add(LanosParamRow("Кратковременная коррекция - Блок 1 (%)", String.format(Locale.US, "%.0f", ObdManager.stft), stftAlert))

        // 15. Долговременная коррекция LTFT
        val ltftAlert = ObdManager.ltft < -12.0 || ObdManager.ltft > 12.0
        rows.add(LanosParamRow("Долговременная коррекция - Блок 1 (%)", String.format(Locale.US, "%.0f", ObdManager.ltft), ltftAlert))

        // 16. Лямбда-зонд 1
        val o2Alert = warm && running && (ObdManager.o2Volt < 0.05 || ObdManager.o2Volt > 0.95)
        rows.add(LanosParamRow("Датчик кислорода 1 (В)", String.format(Locale.US, "%.2f", ObdManager.o2Volt), o2Alert))

        // 17. Признак выключения двигателя
        rows.add(LanosParamRow("Признак выключения двигателя", if (!running) "Да" else "Нет", false))

        // 18. Признак холостого хода
        rows.add(LanosParamRow("Признак холостого хода", if (idle) "Да" else "Нет", false))

        // 19. Признак обогащения
        val enrich = ObdManager.enrichFlag
        rows.add(LanosParamRow("Признак обогащения топливной смеси", if (enrich) "Да" else "Нет", false))

        return rows
    }

    // Каналы АЦП (расчёт напряжения датчиков для Ланоса)
    fun buildAdcChannels(): List<LanosParamRow> {
        val list = ArrayList<LanosParamRow>()

        // ДАД (MAP): ~0.4 В при 20 кПа, ~4.8 В при 105 кПа
        val mapV = 0.4 + ((ObdManager.mapKpa - 20.0) / 85.0) * 4.4
        val mapAlert = mapV < 0.2 || mapV > 4.9
        list.add(LanosParamRow("Канал АЦП: ДАД (MAP)", String.format(Locale.US, "%.2f В", mapV), mapAlert))

        // ДПДЗ (TPS): ~0.5 В при 0%, ~4.5 В при 100%
        val tpsV = 0.5 + (ObdManager.tps / 100.0) * 4.0
        val tpsAlert = tpsV < 0.2 || tpsV > 4.8
        list.add(LanosParamRow("Канал АЦП: ДПДЗ (TPS)", String.format(Locale.US, "%.2f В", tpsV), tpsAlert))

        // ДТВ (IAT) — NTC: приблизительно
        val iatV = ntcVoltage(ObdManager.iat)
        val iatAlert = iatV < 0.15 || iatV > 4.85
        list.add(LanosParamRow("Канал АЦП: ДТВ (IAT)", String.format(Locale.US, "%.2f В", iatV), iatAlert))

        // ДТОЖ (ECT) — NTC
        val ectV = ntcVoltage(ObdManager.coolant)
        val ectAlert = ectV < 0.15 || ectV > 4.85
        list.add(LanosParamRow("Канал АЦП: ДТОЖ (ECT)", String.format(Locale.US, "%.2f В", ectV), ectAlert))

        // Напряжение бортсети
        list.add(LanosParamRow("Канал АЦП: Бортсеть", String.format(Locale.US, "%.2f В", ObdManager.batteryV), ObdManager.batteryV < 10.5))

        return list
    }

    fun buildEcuParams(): List<LanosParamRow> {
        return listOf(
            LanosParamRow("Автомобиль", "Chevrolet Lanos 1.5 8V Euro-3 (2008)", false),
            LanosParamRow("Протокол связи", ObdManager.protocolName, false),
            LanosParamRow("VIN", ObdManager.vin, false),
            LanosParamRow("Имя ЭБУ", ObdManager.ecuName, false),
            LanosParamRow("Версия калибровок", ObdManager.calId, false),
            LanosParamRow("Объём двигателя", "1.5 л / 4 цилиндра / 8 клапанов", false),
            LanosParamRow("Метод расчёта воздуха", "ДАД + ДТВ (Speed Density)", false),
            LanosParamRow("Объём топливного бака", "${ObdManager.tankLiters.toInt()} л", false),
            LanosParamRow("Состояние ЭБУ", if (ObdManager.ecuConnected) "Подключено" else "Нет связи", !ObdManager.ecuConnected)
        )
    }

    // Приближённая кривая NTC-датчика (2.2 кОм pull-up, 5 В)
    private fun ntcVoltage(tempC: Double): Double {
        // R(T) для типичного NTC Ланоса
        val t = tempC.coerceIn(-40.0, 130.0)
        val rNtc = 10000.0 * Math.exp(3900.0 * (1.0 / (t + 273.15) - 1.0 / 298.15)) // 10к при 25°C
        // pull-up 2.2k к 5V
        val rPull = 2200.0
        return 5.0 * (rNtc / (rNtc + rPull))
    }

    // Проверка нормы для экрана «Все датчики» по ключу
    fun isSensorAlert(key: String): Boolean {
        return when (key) {
            "rpm" -> ObdManager.rpm > 6000 || (ObdManager.rpm > 300 && ObdManager.rpm < 650)
            "speed" -> ObdManager.speed > 180
            "coolant" -> ObdManager.coolant > 105
            "iat" -> ObdManager.iat > 55 || ObdManager.iat < -35
            "map" -> ObdManager.mapKpa > 103
            "tps" -> ObdManager.tps > 102
            "timing" -> ObdManager.timing > 45 || ObdManager.timing < -10
            "load" -> ObdManager.loadPct > 95
            "stft" -> ObdManager.stft > 15 || ObdManager.stft < -15
            "ltft" -> ObdManager.ltft > 12 || ObdManager.ltft < -12
            "o2" -> ObdManager.coolant >= 70 && (ObdManager.o2Volt < 0.05 || ObdManager.o2Volt > 0.95)
            "volt" -> ObdManager.batteryV < 12.5 || ObdManager.batteryV > 15.0
            "inj" -> ObdManager.injectionMs > 3.4
            "air" -> ObdManager.airMassKgH > 10.2 && ObdManager.rpm < 1050
            "cycle_air" -> ObdManager.cycleAirMg > 84.0 && ObdManager.rpm < 1050
            "lph" -> ObdManager.instantLph > 1.4 && ObdManager.rpm < 1050
            "l100" -> ObdManager.speed >= 5 && ObdManager.instantL100 > 18.0
            else -> false
        }
    }
}

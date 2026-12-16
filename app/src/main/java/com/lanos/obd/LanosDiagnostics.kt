package com.lanos.obd

import java.util.Locale

data class LanosParamRow(
    val title: String,
    val value: String,
    val isAlert: Boolean
)

object LanosDiagnostics {

    // Настраиваемые пороги для Ланос 1.5 8V Euro-3 (как в OpenDiag)
    var normDesiredIdleMax: Double = 900.0
    var normInjectionMsMax: Double = 3.4
    var normAirMassMax: Double = 10.2
    var normCycleAirMax: Double = 84.0
    var normFuelLphIdleMax: Double = 1.2
    var normCoolantMax: Double = 105.0
    var normVoltMin: Double = 12.5
    var normVoltMax: Double = 15.0

    // Формат с запятой как в OpenDiag (15,5 / 3,98)
    fun fmt(v: Double, decimals: Int = 1): String {
        return String.format(Locale.US, "%.${decimals}f", v).replace('.', ',')
    }

    fun buildParams(): List<LanosParamRow> {
        val rows = ArrayList<LanosParamRow>()
        val warm = ObdManager.coolant >= 70.0
        val running = ObdManager.rpm > 300.0
        val idle = running && ObdManager.rpm < 1050.0 && ObdManager.tps < 3.0 && ObdManager.speed < 2.0

        // 1. Угол опережения зажигания (°ПКВ)
        val timingAlert = running && (ObdManager.timing < -10.0 || ObdManager.timing > 45.0)
        rows.add(LanosParamRow("Угол опережения зажигания (°ПКВ)", fmt(ObdManager.timing, 1), timingAlert))

        // 2. Скорость автомобиля (км/час)
        rows.add(LanosParamRow("Скорость автомобиля (км/час)", ObdManager.speed.toInt().toString(), ObdManager.speed > 180.0))

        // 3. Напряжение бортсети (В)
        val voltAlert = (running && (ObdManager.batteryV < normVoltMin || ObdManager.batteryV > normVoltMax)) ||
                ObdManager.batteryV < 10.5
        rows.add(LanosParamRow("Напряжение бортсети (В)", fmt(ObdManager.batteryV, 1), voltAlert))

        // 4. Желаемые обороты холостого хода (об/мин)
        val desired = ObdManager.desiredIdleRpm
        val desiredAlert = warm && (desired > normDesiredIdleMax || desired < 760.0)
        rows.add(LanosParamRow("Желаемые обороты холостого хода (об/мин)", fmt(desired, 0), desiredAlert))

        // 5. Длительность импульса впрыска (мсек)
        val injAlert = running && ObdManager.injectionMs > normInjectionMsMax
        rows.add(LanosParamRow("Длительность импульса впрыска (мсек)", fmt(ObdManager.injectionMs, 2), injAlert))

        // 6. Массовый расход воздуха (кг/час)
        val airAlert = running && (idle || ObdManager.rpm < 1500.0) && ObdManager.airMassKgH > normAirMassMax
        rows.add(LanosParamRow("Массовый расход воздуха (кг/час)", fmt(ObdManager.airMassKgH, 1), airAlert))

        // 7. Цикловой расход воздуха (мг/такт)
        val cycleAlert = running && (idle || ObdManager.rpm < 1500.0) && ObdManager.cycleAirMg > normCycleAirMax
        rows.add(LanosParamRow("Цикловой расход воздуха (мг/такт)", fmt(ObdManager.cycleAirMg, 2), cycleAlert))

        // 8. Часовой расход топлива (л/час)
        val lphAlert = idle && ObdManager.instantLph > normFuelLphIdleMax
        rows.add(LanosParamRow("Часовой расход топлива (л/час)", fmt(ObdManager.instantLph, 2), lphAlert))

        // 9. Путевой расход топлива (л/100км)
        val pathFuel = if (ObdManager.speed < 5.0) "---" else fmt(ObdManager.instantL100, 1)
        val pathAlert = ObdManager.speed >= 5.0 && ObdManager.instantL100 > 18.0
        rows.add(LanosParamRow("Путевой расход топлива (л/100км)", pathFuel, pathAlert))

        // 10. Признак выключения двигателя
        rows.add(LanosParamRow("Признак выключения двигателя", if (!running) "Да" else "Нет", false))

        // 11. Признак холостого хода
        rows.add(LanosParamRow("Признак холостого хода", if (idle) "Да" else "Нет", false))

        // 12. Признак обогащения
        rows.add(LanosParamRow("Признак обогащения по лямбда-регулированию", if (ObdManager.enrichFlag) "Да" else "Нет", false))

        // 13. Обороты двигателя
        val rpmAlert = running && (ObdManager.rpm < 650.0 || ObdManager.rpm > 6000.0)
        rows.add(LanosParamRow("Обороты двигателя (об/мин)", ObdManager.rpm.toInt().toString(), rpmAlert))

        // 14. Температура охлаждающей жидкости
        val coolAlert = ObdManager.coolant > normCoolantMax || (warm && ObdManager.coolant < 75.0)
        rows.add(LanosParamRow("Температура охлаждающей жидкости (°C)", ObdManager.coolant.toInt().toString(), coolAlert))

        // 15. Температура всасываемого воздуха (ДТВ)
        val iatAlert = ObdManager.iat > 55.0 || ObdManager.iat < -35.0
        rows.add(LanosParamRow("Температура всасываемого воздуха (°C)", ObdManager.iat.toInt().toString(), iatAlert))

        // 16. Давление во впуске (ДАД, MAP)
        val mapAlert = (idle && warm && (ObdManager.mapKpa > 50.0 || ObdManager.mapKpa < 22.0)) || ObdManager.mapKpa > 103.0
        rows.add(LanosParamRow("Давление во впускном коллекторе (кПа)", ObdManager.mapKpa.toInt().toString(), mapAlert))

        // 17. Положение дроссельной заслонки
        rows.add(LanosParamRow("Положение дроссельной заслонки (%)", ObdManager.tps.toInt().toString(), ObdManager.tps > 102.0))

        // 18. STFT / LTFT
        val stftAlert = ObdManager.stft > 15.0 || ObdManager.stft < -15.0
        rows.add(LanosParamRow("Кратковременная коррекция - Блок 1 (%)", fmt(ObdManager.stft, 0), stftAlert))

        val ltftAlert = ObdManager.ltft > 12.0 || ObdManager.ltft < -12.0
        rows.add(LanosParamRow("Долговременная коррекция - Блок 1 (%)", fmt(ObdManager.ltft, 0), ltftAlert))

        // 19. Лямбда-зонд 1
        val o2Alert = warm && running && (ObdManager.o2Volt < 0.05 || ObdManager.o2Volt > 0.95)
        rows.add(LanosParamRow("Датчик кислорода 1 (В)", fmt(ObdManager.o2Volt, 2), o2Alert))

        // 20. Нагрузка на двигатель
        rows.add(LanosParamRow("Расчётная нагрузка на двигатель (%)", ObdManager.loadPct.toInt().toString(), ObdManager.loadPct > 95.0))

        return rows
    }

    // Каналы АЦП для Ланос (напряжения и условные коды АЦП)
    fun buildAdcChannels(): List<LanosParamRow> {
        val list = ArrayList<LanosParamRow>()

        val mapV = 0.4 + ((ObdManager.mapKpa - 20.0) / 85.0) * 4.4
        val mapAdc = ((mapV / 5.0) * 255).toInt().coerceIn(0, 255)
        list.add(LanosParamRow("АЦП ДАД (MAP)", "${fmt(mapV, 2)} В  (код $mapAdc)", mapV < 0.2 || mapV > 4.9))

        val tpsV = 0.5 + (ObdManager.tps / 100.0) * 4.0
        val tpsAdc = ((tpsV / 5.0) * 255).toInt().coerceIn(0, 255)
        list.add(LanosParamRow("АЦП ДПДЗ (TPS)", "${fmt(tpsV, 2)} В  (код $tpsAdc)", tpsV < 0.2 || tpsV > 4.8))

        val iatV = ntcVoltage(ObdManager.iat)
        list.add(LanosParamRow("АЦП ДТВ (IAT)", "${fmt(iatV, 2)} В", iatV < 0.15 || iatV > 4.85))

        val ectV = ntcVoltage(ObdManager.coolant)
        list.add(LanosParamRow("АЦП ДТОЖ (ECT)", "${fmt(ectV, 2)} В", ectV < 0.15 || ectV > 4.85))

        list.add(LanosParamRow("АЦП Бортсеть", "${fmt(ObdManager.batteryV, 2)} В", ObdManager.batteryV < 10.5))

        return list
    }

    fun buildEcuParams(): List<LanosParamRow> {
        return listOf(
            LanosParamRow("Марка / модель", "Chevrolet Lanos 1.5 8V Euro-3", false),
            LanosParamRow("Год выпуска", "2008", false),
            LanosParamRow("ЭБУ", ObdManager.ecuName, false),
            LanosParamRow("Протокол связи", ObdManager.protocolName, false),
            LanosParamRow("VIN", ObdManager.vin, false),
            LanosParamRow("Калибровка / прошивка", ObdManager.calId, false),
            LanosParamRow("Объём двигателя", "1.5 л / 4 цилиндра / 8 клапанов", false),
            LanosParamRow("Тип топливной системы", "Распределённый впрыск (ДАД + ДТВ)", false),
            LanosParamRow("Объём топливного бака", "${ObdManager.tankLiters.toInt()} л", false),
            LanosParamRow("Состояние ELM327", if (ObdManager.elmConnected) "Подключен" else "Отключен", !ObdManager.elmConnected),
            LanosParamRow("Состояние ЭБУ", if (ObdManager.ecuConnected) "Подключен" else "Нет связи", !ObdManager.ecuConnected)
        )
    }

    private fun ntcVoltage(tempC: Double): Double {
        val t = tempC.coerceIn(-40.0, 130.0)
        val rNtc = 10000.0 * Math.exp(3900.0 * (1.0 / (t + 273.15) - 1.0 / 298.15))
        val rPull = 2200.0
        return 5.0 * (rNtc / (rNtc + rPull))
    }
}

package com.lanos.obd

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity() {

    private lateinit var container: FrameLayout
    private var currentScreen = "home"
    private var savedMac = ""

    private val bgBlack = Color.parseColor("#000000")
    private val bgTopBar = Color.parseColor("#424242")
    private val blueAccent = Color.parseColor("#0088FF")
    private val textWhite = Color.WHITE
    private val textGrey = Color.parseColor("#AAAAAA")
    private val alertRed = Color.parseColor("#E60000")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ObdManager.initPrefs(this)
        savedMac = getSharedPreferences("lanos_prefs", MODE_PRIVATE).getString("mac", "") ?: ""

        container = FrameLayout(this)
        container.setBackgroundColor(bgBlack)
        setContentView(container)

        ObdManager.setListener {
            when (currentScreen) {
                "home" -> renderHome()
                "dash" -> renderDash()
                "widgets" -> renderWidgets()
                "sensors" -> renderSensors()
                "graphs" -> renderGraphs()
                "dtc" -> renderDtc()
                "stats" -> renderStats()
                "accel" -> renderAccel()
                "mode06" -> renderMode06()
                "ecuinfo" -> renderEcuInfo()
                "logging" -> renderLogging()
                "opendiag" -> renderOpenDiag()
            }
        }
        requestPermsIfNeeded()
        renderHome()
    }

    private fun requestPermsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN), 1
            )
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun makeTopBar(title: String, onBack: (() -> Unit)? = null, rightText: String = "", onRight: (() -> Unit)? = null): LinearLayout {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setBackgroundColor(bgTopBar)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(10), dp(10), dp(10), dp(10))

        if (onBack != null) {
            val back = TextView(this)
            back.text = "< Назад"
            back.setTextColor(textWhite)
            back.textSize = 16f
            back.setPadding(dp(4), dp(4), dp(12), dp(4))
            back.setOnClickListener { onBack() }
            bar.addView(back)
        }

        val tv = TextView(this)
        tv.text = title
        tv.setTextColor(textWhite)
        tv.textSize = 20f
        tv.gravity = Gravity.CENTER
        tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        bar.addView(tv)

        if (rightText.isNotEmpty()) {
            val r = TextView(this)
            r.text = rightText
            r.setTextColor(blueAccent)
            r.textSize = 15f
            r.setPadding(dp(8), dp(4), dp(4), dp(4))
            if (onRight != null) r.setOnClickListener { onRight() }
            bar.addView(r)
        }
        return bar
    }

    private fun makeRow(label: String, value: String, isAlert: Boolean = false, onClick: (() -> Unit)? = null): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(12), dp(8), dp(12), dp(8))
        row.setBackgroundColor(bgBlack)
        if (onClick != null) row.setOnClickListener { onClick() }

        val tvLabel = TextView(this)
        tvLabel.text = label
        tvLabel.setTextColor(textWhite)
        tvLabel.textSize = 15f
        tvLabel.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        row.addView(tvLabel)

        val tvVal = TextView(this)
        tvVal.text = value
        tvVal.setTextColor(textWhite)
        tvVal.textSize = 16f
        tvVal.gravity = Gravity.CENTER
        tvVal.setPadding(dp(10), dp(4), dp(10), dp(4))
        val bg = GradientDrawable()
        bg.cornerRadius = dp(2).toFloat()
        bg.setColor(if (isAlert) alertRed else Color.parseColor("#2E2E2E"))
        tvVal.background = bg
        row.addView(tvVal)

        val wrapper = LinearLayout(this)
        wrapper.orientation = LinearLayout.VERTICAL
        wrapper.addView(row)
        val div = View(this)
        div.setBackgroundColor(Color.parseColor("#444444"))
        div.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        wrapper.addView(div)
        return wrapper
    }

    // === ГЛАВНЫЙ ЭКРАН ===
    private fun renderHome() {
        currentScreen = "home"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Lanos OBD Scanner — 1.5 8V Euro-3"))

        val scroll = ScrollView(this)
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(8), dp(8), dp(8), dp(8))

        val grid = GridLayout(this)
        grid.columnCount = 3
        grid.rowCount = 5

        val items = listOf(
            Triple("Параметры\n(OpenDiag)", "📊", "opendiag"),
            Triple("Панель\nприборов", "🏎", "dash"),
            Triple("Виджеты\n(2×3)", "⏱", "widgets"),
            Triple("Все\nдатчики", "📋", "sensors"),
            Triple("Показатели\n(графики)", "📈", "graphs"),
            Triple("Ошибки\n(DTC)", "⚙", "dtc"),
            Triple("Стоп-кадр", "💾", "freeze"),
            Triple("Мониторинг\nЭБУ", "📝", "mode06"),
            Triple("Замер\nразгона", "🏁", "accel"),
            Triple("Статистика", "⛽", "stats"),
            Triple("Идентиф.\nЭБУ", "🔲", "ecuinfo"),
            Triple("Запись\nданных", "🔴", "logging"),
            Triple("Настройки", "⚙", "settings")
        )

        for ((label, icon, action) in items) {
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER
            cell.setPadding(dp(6), dp(14), dp(6), dp(14))
            cell.layoutParams = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            }
            cell.setOnClickListener { handleMenuAction(action) }

            val tvIcon = TextView(this)
            tvIcon.text = icon
            tvIcon.textSize = 30f
            tvIcon.setTextColor(blueAccent)
            tvIcon.gravity = Gravity.CENTER
            cell.addView(tvIcon)

            val tvLabel = TextView(this)
            tvLabel.text = label
            tvLabel.setTextColor(textWhite)
            tvLabel.textSize = 13f
            tvLabel.gravity = Gravity.CENTER
            tvLabel.setPadding(0, dp(6), 0, 0)
            cell.addView(tvLabel)

            grid.addView(cell)
        }
        content.addView(grid)

        content.addView(makeRow("Протокол OBD2", ObdManager.protocolName))
        content.addView(makeRow("VIN", ObdManager.vin))
        content.addView(makeRow("Имя ЭБУ", ObdManager.ecuName))
        content.addView(makeRow("Версия калибровок", ObdManager.calId))
        content.addView(makeRow("Подключение к ELM", if (ObdManager.elmConnected) "Подключено" else "Отключено", !ObdManager.elmConnected))
        content.addView(makeRow("Подключение к ЭБУ", if (ObdManager.ecuConnected) "Подключено" else "Отключено", !ObdManager.ecuConnected))

        val btnConn = Button(this)
        btnConn.text = if (ObdManager.elmConnected) "Отключить ELM327" else "Подключить ELM327 v1.5 (Bluetooth)"
        btnConn.setTextColor(textWhite)
        btnConn.setBackgroundColor(if (ObdManager.elmConnected) Color.parseColor("#D32F2F") else Color.parseColor("#1976D2"))
        btnConn.setOnClickListener {
            if (ObdManager.elmConnected) {
                ObdManager.disconnect()
                renderHome()
            } else {
                chooseBluetoothDevice()
            }
        }
        content.addView(btnConn)

        val tvStatus = TextView(this)
        tvStatus.text = ObdManager.statusLine
        tvStatus.setTextColor(if (ObdManager.ecuConnected) Color.parseColor("#00E676") else Color.parseColor("#FFB300"))
        tvStatus.textSize = 14f
        tvStatus.setPadding(dp(8), dp(8), dp(8), dp(16))
        content.addView(tvStatus)

        scroll.addView(content)
        root.addView(scroll)
        setScreen(root)
    }

    private fun handleMenuAction(action: String) {
        when (action) {
            "opendiag" -> renderOpenDiag()
            "dash" -> renderDash()
            "widgets" -> renderWidgets()
            "sensors" -> renderSensors()
            "graphs" -> renderGraphs()
            "dtc" -> renderDtc()
            "freeze" -> { ObdManager.readFreezeFrame(); renderDtc() }
            "mode06" -> { ObdManager.readMode06(); renderMode06() }
            "accel" -> renderAccel()
            "stats" -> renderStats()
            "ecuinfo" -> { ObdManager.readEcuInfo(); renderEcuInfo() }
            "logging" -> renderLogging()
            "settings" -> renderSettings()
        }
    }

    private fun setScreen(view: View) {
        container.removeAllViews()
        container.addView(view)
    }

    // === НОВЫЙ ЭКРАН В СТИЛЕ OPENDIAG С КРАСНОЙ ПОДСВЕТКОЙ ===
    private fun renderOpenDiag() {
        currentScreen = "opendiag"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL

        // Шапка как в OpenDiag
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.setBackgroundColor(Color.parseColor("#1A1A1A"))
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(8), dp(8), dp(8), dp(8))

        val back = TextView(this).apply {
            text = "< Назад"
            setTextColor(textWhite); textSize = 16f
            setOnClickListener { renderHome() }
        }
        val title = TextView(this).apply {
            text = "Параметры ЭБУ (Lanos)"
            setTextColor(textWhite); textSize = 18f; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val connState = TextView(this).apply {
            text = if (ObdManager.ecuConnected) "● Подключен" else "○ Нет связи"
            setTextColor(if (ObdManager.ecuConnected) Color.parseColor("#00E676") else Color.RED)
            textSize = 13f
        }
        top.addView(back); top.addView(title); top.addView(connState)
        root.addView(top)

        // Вкладки
        val tabs = LinearLayout(this)
        tabs.orientation = LinearLayout.HORIZONTAL
        tabs.setBackgroundColor(Color.parseColor("#121212"))
        val tabNames = listOf("Информация", "Параметры", "Ошибки")
        tabNames.forEachIndexed { idx, name ->
            val tab = TextView(this)
            tab.text = name
            tab.setTextColor(if (idx == 1) textWhite else textGrey)
            tab.textSize = 14f
            tab.gravity = Gravity.CENTER
            tab.setPadding(dp(6), dp(10), dp(6), dp(10))
            tab.setBackgroundColor(if (idx == 1) Color.parseColor("#333333") else Color.parseColor("#1E1E1E"))
            tab.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            tab.setOnClickListener {
                when (idx) {
                    0 -> renderEcuInfo()
                    1 -> renderOpenDiag()
                    2 -> renderDtc()
                }
            }
            tabs.addView(tab)
        }
        root.addView(tabs)

        // Таблица параметров с подсветкой красным
        val scroll = ScrollView(this)
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setBackgroundColor(Color.parseColor("#0D0D0D"))

        val params = LanosDiagnostics.buildParams()
        for (p in params) {
            list.addView(makeRow(p.title, p.value, p.isAlert))
        }

        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Нижние кнопки как в OpenDiag: Параметры ЭБУ | Каналы АЦП
        val bottomBar = LinearLayout(this)
        bottomBar.orientation = LinearLayout.HORIZONTAL
        bottomBar.setBackgroundColor(Color.parseColor("#1A1A1A"))
        bottomBar.setPadding(dp(6), dp(6), dp(6), dp(6))

        val btnEcu = Button(this).apply {
            text = "Параметры ЭБУ"
            setTextColor(textWhite)
            setBackgroundColor(Color.parseColor("#37474F"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showListDialog("Параметры ЭБУ", LanosDiagnostics.buildEcuParams()) }
        }
        val btnAdc = Button(this).apply {
            text = "Каналы АЦП"
            setTextColor(textWhite)
            setBackgroundColor(Color.parseColor("#455A64"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showListDialog("Каналы АЦП (напряжения датчиков)", LanosDiagnostics.buildAdcChannels()) }
        }
        bottomBar.addView(btnEcu); bottomBar.addView(btnAdc)
        root.addView(bottomBar)

        setScreen(root)
    }

    private fun showListDialog(title: String, rows: List<LanosParamRow>) {
        val containerList = LinearLayout(this)
        containerList.orientation = LinearLayout.VERTICAL
        containerList.setPadding(dp(12), dp(8), dp(12), dp(8))
        for (r in rows) {
            containerList.addView(makeRow(r.title, r.value, r.isAlert))
        }
        val scroll = ScrollView(this)
        scroll.addView(containerList)
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton("Закрыть", null)
            .show()
    }

    // === КЛАССИЧЕСКАЯ СИНЯЯ ПАНЕЛЬ ПРИБОРОВ ===
    private fun renderDash() {
        currentScreen = "dash"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Панель приборов (Ланос)", { renderHome() }, "1/2"))

        val gRpm = GaugeView(this)
        gRpm.style = GaugeView.STYLE_CLASSIC_BLUE
        gRpm.title = "Обороты двигателя"
        gRpm.unit = "rpm"
        gRpm.minValue = 0f; gRpm.maxValue = 7000f; gRpm.majorStep = 1000f
        gRpm.redStart = 5800f; gRpm.redEnd = 7000f
        gRpm.value = ObdManager.rpm.toFloat()
        root.addView(gRpm, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 2f))

        val bottomRow = LinearLayout(this)
        bottomRow.orientation = LinearLayout.HORIZONTAL

        val spdBox = LinearLayout(this)
        spdBox.orientation = LinearLayout.VERTICAL
        spdBox.gravity = Gravity.CENTER
        spdBox.setBackgroundColor(Color.parseColor("#082F6B"))
        val tvSpdTitle = TextView(this).apply {
            text = "Скорость"; setTextColor(textWhite); textSize = 18f
        }
        val tvSpdVal = TextView(this).apply {
            text = ObdManager.speed.toInt().toString(); setTextColor(textWhite); textSize = 56f
        }
        val tvSpdUnit = TextView(this).apply {
            text = "km/h"; setTextColor(textWhite); textSize = 18f
        }
        spdBox.addView(tvSpdTitle); spdBox.addView(tvSpdVal); spdBox.addView(tvSpdUnit)

        val gCool = GaugeView(this)
        gCool.style = GaugeView.STYLE_CLASSIC_BLUE
        gCool.title = "Темп. ОЖ"
        gCool.unit = "°C"
        gCool.minValue = -20f; gCool.maxValue = 120f; gCool.majorStep = 20f
        gCool.redStart = 105f; gCool.redEnd = 120f
        gCool.value = ObdManager.coolant.toFloat()

        bottomRow.addView(spdBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        bottomRow.addView(gCool, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        root.addView(bottomRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.4f))

        setScreen(root)
    }

    // === ТЁМНЫЕ КРУГЛЫЕ ВИДЖЕТЫ 2×3 ===
    private fun renderWidgets() {
        currentScreen = "widgets"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL

        val rec = if (ObdManager.isLogging) "REC ●" else "REC"
        root.addView(makeTopBar("Виджеты (Ланос)", { renderHome() }, rec, { renderLogging() }))

        val grid = GridLayout(this)
        grid.columnCount = 2
        grid.rowCount = 3
        grid.setBackgroundColor(bgBlack)

        fun addGauge(col: Int, row: Int, title: String, unit: String, min: Float, max: Float, step: Float, cyanS: Float, cyanE: Float, redS: Float, redE: Float, value: Float, decimals: Int, color: Int) {
            val gv = GaugeView(this)
            gv.style = GaugeView.STYLE_DARK_WIDGET
            gv.title = title; gv.unit = unit
            gv.minValue = min; gv.maxValue = max; gv.majorStep = step
            gv.cyanStart = cyanS; gv.cyanEnd = cyanE
            gv.redStart = redS; gv.redEnd = redE
            gv.value = value; gv.decimals = decimals; gv.centerTextColor = color

            val lp = GridLayout.LayoutParams().apply {
                width = 0; height = 0
                columnSpec = GridLayout.spec(col, 1f)
                rowSpec = GridLayout.spec(row, 1f)
            }
            grid.addView(gv, lp)
        }

        addGauge(0, 0, "Напряжение", "В", 8f, 16f, 1f, 12f, 14.5f, 15f, 16f,
            ObdManager.batteryV.toFloat(), 1, Color.parseColor("#69F0AE"))
        addGauge(1, 0, "STFT1", "%", -100f, 100f, 20f, -15f, 15f, 30f, 100f,
            ObdManager.stft.toFloat(), 1, Color.parseColor("#40C4FF"))
        addGauge(0, 1, "ECT (ОЖ)", "°C", -40f, 200f, 20f, 40f, 95f, 115f, 200f,
            ObdManager.coolant.toFloat(), 0, Color.parseColor("#FFAB40"))
        addGauge(1, 1, "Speed", "км/ч", 0f, 200f, 20f, 0f, 110f, 160f, 200f,
            ObdManager.speed.toFloat(), 0, Color.parseColor("#EEFF41"))
        addGauge(0, 2, "RPM", "об/мин", 0f, 8f, 1f, 0.8f, 4.5f, 6.2f, 8f,
            (ObdManager.rpm / 1000.0).toFloat(), 1, Color.parseColor("#FF5252"))
        addGauge(1, 2, "MAP (ДАД)", "кПа", 20f, 105f, 10f, 30f, 65f, 85f, 105f,
            ObdManager.mapKpa.toFloat(), 0, Color.parseColor("#00E5FF"))

        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setScreen(root)
    }

    // === ВСЕ ДАТЧИКИ (С КРАСНОЙ ПОДСВЕТКОЙ ВНЕ НОРМЫ) ===
    private fun renderSensors() {
        currentScreen = "sensors"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Все датчики (Lanos 1.5 8V)", { renderHome() }, "Обновить") { renderSensors() })

        val scroll = ScrollView(this)
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL

        val rows = listOf(
            Triple("rpm", "Обороты двигателя", "${ObdManager.rpm.toInt()} rpm"),
            Triple("rpm", "Обороты двигателя x1000", String.format(Locale.US, "%.2f rpm", ObdManager.rpm / 1000.0)),
            Triple("speed", "Скорость автомобиля", "${ObdManager.speed.toInt()} km/h"),
            Triple("coolant", "Температура охлаждающей жидкости", "${ObdManager.coolant.toInt()} °C"),
            Triple("iat", "Температура всасываемого воздуха (ДТВ)", "${ObdManager.iat.toInt()} °C"),
            Triple("map", "Давление во впускном коллекторе (ДАД)", "${ObdManager.mapKpa.toInt()} kPa"),
            Triple("tps", "Положение дроссельной заслонки", "${ObdManager.tps.toInt()} %"),
            Triple("timing", "Угол опережения зажигания", String.format(Locale.US, "%.1f °", ObdManager.timing)),
            Triple("load", "Расчетное значение нагрузки на двигатель", "${ObdManager.loadPct.toInt()} %"),
            Triple("stft", "Кратковременная коррекция - Блок 1", String.format(Locale.US, "%.0f %%", ObdManager.stft)),
            Triple("ltft", "Долговременная коррекция - Блок 1", String.format(Locale.US, "%.0f %%", ObdManager.ltft)),
            Triple("o2", "Датчик кислорода 1 Блок 1 Напряжение", String.format(Locale.US, "%.2f V", ObdManager.o2Volt)),
            Triple("volt", "Напряжение (ELM327)", String.format(Locale.US, "%.1f V", ObdManager.batteryV)),
            Triple("", "Статус топливной системы", ObdManager.fuelStatus),
            Triple("", "Расчетный наддув / разрежение (ДАД+ДТВ)", String.format(Locale.US, "%.2f bar", ObdManager.boostBar)),
            Triple("inj", "Длительность импульса впрыска", String.format(Locale.US, "%.2f мс", ObdManager.injectionMs)),
            Triple("air", "Массовый расход воздуха", String.format(Locale.US, "%.1f кг/ч", ObdManager.airMassKgH)),
            Triple("cycle_air", "Цикловой расход воздуха", String.format(Locale.US, "%.2f мг/такт", ObdManager.cycleAirMg)),
            Triple("lph", "Мгновенный расход топлива (л/ч)", String.format(Locale.US, "%.2f L/h", ObdManager.instantLph)),
            Triple("l100", "Мгновенный расход топлива (л/100 км)", String.format(Locale.US, "%.2f L/100km", ObdManager.instantL100)),
            Triple("", "Средний расход топлива (л/100 км)", String.format(Locale.US, "%.2f L/100km", ObdManager.avgL100)),
            Triple("", "Средний расход топлива (общий)", String.format(Locale.US, "%.2f L/100km", ObdManager.avgL100Total)),
            Triple("", "Пройденный путь", String.format(Locale.US, "%.2f km", ObdManager.distTripKm)),
            Triple("", "Пройденный путь (общий)", String.format(Locale.US, "%.2f km", ObdManager.distTotalKm)),
            Triple("", "Использовано топлива", String.format(Locale.US, "%.2f L", ObdManager.fuelUsedTripL)),
            Triple("", "Использовано топлива (общий)", String.format(Locale.US, "%.2f L", ObdManager.fuelUsedTotalL)),
            Triple("", "Средняя скорость", String.format(Locale.US, "%.1f km/h", ObdManager.avgSpeedKmh)),
            Triple("", "Стоимость топлива", String.format(Locale.US, "%.2f", ObdManager.costTrip)),
            Triple("", "Ускорение", String.format(Locale.US, "%.2f g", ObdManager.accelG)),
            Triple("", "Моментальная мощность двигателя", String.format(Locale.US, "%.1f hp", ObdManager.powerHp)),
            Triple("", "Статус тестов с момента сброса", "Check Engine: ${if (ObdManager.milOn) "ВКЛ" else "ВЫКЛ"}")
        )

        for ((key, name, value) in rows) {
            val alert = if (key.isEmpty()) false else LanosDiagnostics.isSensorAlert(key)
            list.addView(makeRow(name, value, alert))
        }
        scroll.addView(list)
        root.addView(scroll)
        setScreen(root)
    }

    // === ПОКАЗАТЕЛИ (ГРАФИКИ) ===
    private fun renderGraphs() {
        currentScreen = "graphs"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Показатели: ${ObdManager.graphSlot}", { renderHome() }, "Выбрать") {
            val options = arrayOf("Напряжение", "STFT1", "ECT", "Speed", "RPM", "MAP")
            AlertDialog.Builder(this)
                .setTitle("Параметр графика")
                .setItems(options) { _, which ->
                    ObdManager.selectGraphSlot(options[which])
                    renderGraphs()
                }.show()
        })

        val chart = ChartView(this)
        chart.title = "${ObdManager.graphSlot} (${ObdManager.graphUnit})"
        chart.minY = ObdManager.graphMin
        chart.maxY = ObdManager.graphMax
        chart.points = ObdManager.graphHistory[ObdManager.graphSlot]?.toList() ?: emptyList()
        val nowStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        chart.timeLabels = listOf(nowStr, nowStr, nowStr, nowStr, nowStr, nowStr, nowStr)

        root.addView(chart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setScreen(root)
    }

    // === ОШИБКИ (DTC) ===
    private fun renderDtc() {
        currentScreen = "dtc"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Ошибки (DTC) — Ланос", { renderHome() }))

        val btnRead = Button(this).apply {
            text = "Считать сохранённые ошибки (Mode 03)"
            setTextColor(textWhite); setBackgroundColor(Color.parseColor("#1976D2"))
            setOnClickListener { ObdManager.readDtc(3) }
        }
        val btnPending = Button(this).apply {
            text = "Ожидающие ошибки (Mode 07)"
            setTextColor(textWhite); setBackgroundColor(Color.parseColor("#455A64"))
            setOnClickListener { ObdManager.readDtc(7) }
        }
        val btnFreeze = Button(this).apply {
            text = "Стоп-кадр (Mode 02)"
            setTextColor(textWhite); setBackgroundColor(Color.parseColor("#455A64"))
            setOnClickListener { ObdManager.readFreezeFrame() }
        }
        val btnClear = Button(this).apply {
            text = "Сбросить ошибки (Mode 04)"
            setTextColor(textWhite); setBackgroundColor(Color.parseColor("#D32F2F"))
            setOnClickListener { ObdManager.clearDtc() }
        }
        root.addView(btnRead); root.addView(btnPending); root.addView(btnFreeze); root.addView(btnClear)

        val scroll = ScrollView(this)
        val tv = TextView(this)
        tv.text = "${ObdManager.dtcResultText}\n\n${ObdManager.freezeFrameText}"
        tv.setTextColor(textWhite); tv.textSize = 16f; tv.setPadding(dp(14), dp(14), dp(14), dp(14))
        scroll.addView(tv)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setScreen(root)
    }

    // === МОНИТОРИНГ ЭБУ (MODE 06) ===
    private fun renderMode06() {
        currentScreen = "mode06"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Мониторинг ЭБУ", { renderHome() }))

        val scroll = ScrollView(this)
        val tv = TextView(this)
        tv.text = ObdManager.mode06Text
        tv.setTextColor(textWhite); tv.textSize = 16f; tv.setPadding(dp(14), dp(14), dp(14), dp(14))
        scroll.addView(tv)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val btn = Button(this).apply {
            text = "Обновить"
            setOnClickListener { ObdManager.readMode06() }
        }
        root.addView(btn)
        setScreen(root)
    }

    // === ИДЕНТИФИКАТОРЫ ЭБУ ===
    private fun renderEcuInfo() {
        currentScreen = "ecuinfo"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Информация / Идентификаторы ЭБУ", { renderHome() }, "Обновить") { ObdManager.readEcuInfo() })

        val scroll = ScrollView(this)
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        for (r in LanosDiagnostics.buildEcuParams()) {
            list.addView(makeRow(r.title, r.value, r.isAlert))
        }
        scroll.addView(list)
        root.addView(scroll)
        setScreen(root)
    }

    // === ЗАМЕР РАЗГОНА ===
    private fun renderAccel() {
        currentScreen = "accel"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("${ObdManager.speed.toInt()} km/h", { renderHome() }, "Сброс") {
            ObdManager.resetAccel()
            renderAccel()
        })

        val scroll = ScrollView(this)
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL

        for ((k, v) in ObdManager.accelTimes) {
            list.addView(makeRow("Время разгона $k km/h", v, false) {
                ObdManager.accelTimes[k] = "00:00.000"
                renderAccel()
            })
        }
        scroll.addView(list)
        root.addView(scroll)
        setScreen(root)
    }

    // === СТАТИСТИКА ===
    private fun renderStats() {
        currentScreen = "stats"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Статистика", { renderHome() }, "Сброс") {
            ObdManager.resetStats(this)
            renderStats()
        })

        val scroll = ScrollView(this)
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(8), dp(8), dp(8), dp(8))

        val grid = GridLayout(this)
        grid.columnCount = 3
        grid.rowCount = 2

        fun addCard(col: Int, row: Int, title: String, valStr: String, unit: String, borderColor: Int) {
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.gravity = Gravity.CENTER
            card.setBackgroundColor(Color.parseColor("#111111"))
            card.setPadding(dp(6), dp(10), dp(6), dp(10))

            val tvT = TextView(this).apply { text = title; setTextColor(textWhite); textSize = 12f; gravity = Gravity.CENTER }
            val tvV = TextView(this).apply { text = valStr; setTextColor(textWhite); textSize = 24f; gravity = Gravity.CENTER }
            val tvU = TextView(this).apply { text = unit; setTextColor(borderColor); textSize = 13f; gravity = Gravity.CENTER }
            card.addView(tvT); card.addView(tvV); card.addView(tvU)

            val lp = GridLayout.LayoutParams().apply {
                width = 0; height = ViewGroup.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(col, 1f)
                rowSpec = GridLayout.spec(row)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            grid.addView(card, lp)
        }

        addCard(0, 0, "Ср. расход топлива", String.format(Locale.US, "%.2f", ObdManager.avgL100), "L/100km", Color.parseColor("#40C4FF"))
        addCard(1, 0, "Средняя скорость", String.format(Locale.US, "%.2f", ObdManager.avgSpeedKmh), "km/h", Color.GRAY)
        addCard(2, 0, "Моточасы", String.format(Locale.US, "%.2f", ObdManager.engineHours), "ч.", Color.parseColor("#FFD600"))
        addCard(0, 1, "Пройденный путь", String.format(Locale.US, "%.2f", ObdManager.distTripKm), "km", Color.parseColor("#FF5252"))
        addCard(1, 1, "Использовано топлива", String.format(Locale.US, "%.2f", ObdManager.fuelUsedTripL), "L", Color.parseColor("#69F0AE"))
        addCard(2, 1, "Стоимость топлива", String.format(Locale.US, "%.2f", ObdManager.costTrip), "$", Color.parseColor("#B388FF"))

        content.addView(grid)

        val chart = ChartView(this)
        chart.title = "Пробег / Расход по поездкам"
        chart.isDotted = true
        chart.minY = 0f; chart.maxY = 60f
        chart.points = listOf(25f, 30f, 36f, 42f, 48f, 52f, 50f, 35f, 15f, 5f)
        chart.timeLabels = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс", "Сегодня", "", "")
        content.addView(chart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(280)))

        val tvNote = TextView(this).apply {
            text = "Профиль: Chevrolet Lanos 1.5 8V Euro-3, бак ${ObdManager.tankLiters.toInt()} л, расчёт по ДАД+ДТВ"
            setTextColor(textGrey); textSize = 13f; setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        content.addView(tvNote)
        scroll.addView(content)
        root.addView(scroll)
        setScreen(root)
    }

    // === ЗАПИСЬ ДАННЫХ ===
    private fun renderLogging() {
        currentScreen = "logging"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Запись данных (CSV)", { renderHome() }))

        val status = TextView(this).apply {
            text = if (ObdManager.isLogging) "● Идёт запись параметров Ланос..." else "Запись остановлена"
            setTextColor(if (ObdManager.isLogging) Color.RED else textWhite)
            textSize = 18f
            setPadding(dp(16), dp(20), dp(16), dp(20))
        }
        root.addView(status)

        val btn = Button(this).apply {
            text = if (ObdManager.isLogging) "Остановить запись" else "Начать запись"
            setOnClickListener {
                if (ObdManager.isLogging) ObdManager.stopLog(this@MainActivity)
                else ObdManager.startLog(this@MainActivity)
                renderLogging()
            }
        }
        root.addView(btn)
        setScreen(root)
    }

    // === НАСТРОЙКИ ===
    private fun renderSettings() {
        currentScreen = "settings"
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(makeTopBar("Настройки (Lanos)", { renderHome() }))

        val scroll = ScrollView(this)
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL

        list.addView(makeRow("Адаптер OBDII ELM327", "Bluetooth (SPP, v1.5)") { chooseBluetoothDevice() })
        list.addView(makeRow("Выбрать устройство", if (savedMac.isEmpty()) "Не выбрано" else savedMac) { chooseBluetoothDevice() })
        list.addView(makeRow("Протокол ЭБУ", "KWP2000 / ISO 14230-4 (Auto)"))
        list.addView(makeRow("Объем топливного бака (л)", ObdManager.tankLiters.toInt().toString()) {
            editNumber("Объем бака (л)", ObdManager.tankLiters) { v ->
                ObdManager.tankLiters = v; ObdManager.savePrefs(this); renderSettings()
            }
        })
        list.addView(makeRow("Объем двигателя (л)", String.format(Locale.US, "%.1f", ObdManager.engineLiters)) {
            editNumber("Объем двигателя (л)", ObdManager.engineLiters) { v ->
                ObdManager.engineLiters = v; ObdManager.savePrefs(this); renderSettings()
            }
        })
        list.addView(makeRow("Количество цилиндров", "4"))
        list.addView(makeRow("Метод расчета наддува", "по ДАД + ДТВ (Ланос)"))
        list.addView(makeRow("Метод расчета расхода", "по ДАД + ДТВ (Speed Density)"))
        list.addView(makeRow("Цена топлива за 1 литр", String.format(Locale.US, "%.2f", ObdManager.fuelPrice)) {
            editNumber("Цена за 1 л", ObdManager.fuelPrice) { v ->
                ObdManager.fuelPrice = v; ObdManager.savePrefs(this); renderSettings()
            }
        })
        list.addView(makeRow("Тип топлива", "Бензин (АИ-95)"))
        list.addView(makeRow("Стехиометрическое AFR", ObdManager.afrStoich.toString()))
        list.addView(makeRow("Коэффициент коррекции скорости", ObdManager.speedCorr.toString()) {
            editNumber("Коррекция скорости", ObdManager.speedCorr) { v ->
                ObdManager.speedCorr = v; ObdManager.savePrefs(this); renderSettings()
            }
        })
        list.addView(makeRow("Сбросить статистику расхода", "Нажмите") {
            ObdManager.resetStats(this); renderSettings()
        })
        list.addView(makeRow("Единицы измерения", "Метрические (км, л/100km, кПа, °C, hp, Nm)"))
        list.addView(makeRow("Ошибки DTC", "KWP2000, скрыть незавершённые: ВКЛ"))
        list.addView(makeRow("Профиль автомобиля", "Chevrolet Lanos 1.5 8V Euro-3 2008"))

        scroll.addView(list)
        root.addView(scroll)
        setScreen(root)
    }

    private fun editNumber(title: String, current: Double, onOk: (Double) -> Unit) {
        val et = EditText(this)
        et.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        et.setText(current.toString())
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(et)
            .setPositiveButton("OK") { _, _ ->
                et.text.toString().replace(",", ".").toDoubleOrNull()?.let { onOk(it) }
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    @SuppressLint("MissingPermission")
    private fun chooseBluetoothDevice() {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermsIfNeeded()
            return
        }
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            Toast.makeText(this, "Bluetooth не поддерживается", Toast.LENGTH_SHORT).show()
            return
        }
        if (!adapter.isEnabled) {
            Toast.makeText(this, "Включите Bluetooth", Toast.LENGTH_SHORT).show()
            return
        }
        val paired = adapter.bondedDevices.toList()
        if (paired.isEmpty()) {
            Toast.makeText(this, "Сначала спарьте ELM327 v1.5 в настройках Bluetooth", Toast.LENGTH_LONG).show()
            return
        }
        val names = paired.map { "${it.name ?: "ELM327"} (${it.address})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Выберите адаптер ELM327")
            .setItems(names) { _, which ->
                val dev = paired[which]
                savedMac = dev.address
                getSharedPreferences("lanos_prefs", MODE_PRIVATE).edit().putString("mac", savedMac).apply()
                ObdManager.connect(savedMac, this)
                renderHome()
            }
            .show()
    }
}

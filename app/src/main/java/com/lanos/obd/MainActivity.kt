package com.lanos.obd

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.util.*

class MainActivity : Activity() {

    private lateinit var container: FrameLayout
    private var savedMac = ""
    private var currentTab = 1 // 0 Информация, 1 Параметры, 2 Ошибки

    private val bgBlack = Color.parseColor("#000000")
    private val valueGrey = Color.parseColor("#3E3E3E")
    private val valueRed = Color.parseColor("#FF0000")
    private val dividerColor = Color.parseColor("#3A3A3A")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ObdManager.initPrefs(this)
        savedMac = getSharedPreferences("lanos_prefs", MODE_PRIVATE).getString("mac", "") ?: ""

        container = FrameLayout(this)
        container.setBackgroundColor(bgBlack)
        setContentView(container)

        ObdManager.setListener { renderOpenDiagScreen() }

        requestPermsIfNeeded()
        renderOpenDiagScreen()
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

    // === ЖЁЛТЫЙ РОМБ OPENDIAG ===
    private inner class DiamondIconView(context: Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            val cx = w / 2f; val cy = h / 2f
            val r = Math.min(w, h) * 0.48f

            // жёлтый ромб
            p.color = Color.parseColor("#FFD600")
            val path = Path()
            path.moveTo(cx, cy - r)
            path.lineTo(cx + r, cy)
            path.lineTo(cx, cy + r)
            path.lineTo(cx - r, cy)
            path.close()
            canvas.drawPath(path, p)

            // чёрный знак внутри (молния/стрелка вверх)
            p.color = Color.BLACK
            val s = r * 0.42f
            val bolt = Path()
            bolt.moveTo(cx + s * 0.15f, cy - s * 1.1f)
            bolt.lineTo(cx - s * 0.55f, cy + s * 0.15f)
            bolt.lineTo(cx - s * 0.05f, cy + s * 0.15f)
            bolt.lineTo(cx - s * 0.25f, cy + s * 1.1f)
            bolt.lineTo(cx + s * 0.55f, cy - s * 0.15f)
            bolt.lineTo(cx + s * 0.05f, cy - s * 0.15f)
            bolt.close()
            canvas.drawPath(bolt, p)
        }
    }

    // === ВЕРХНЯЯ ПАНЕЛЬ OPENDIAG ===
    private fun buildTopBar(): LinearLayout {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(Color.parseColor("#0F0F0F"))
        bar.setPadding(dp(8), dp(6), dp(8), dp(6))

        val menu = TextView(this).apply {
            text = "☰"
            setTextColor(Color.parseColor("#B0B0B0"))
            textSize = 24f
            setPadding(dp(4), dp(2), dp(10), dp(2))
            setOnClickListener { showMainMenu() }
        }
        bar.addView(menu)

        val diamond = DiamondIconView(this)
        bar.addView(diamond, LinearLayout.LayoutParams(dp(34), dp(34)))

        val titles = LinearLayout(this)
        titles.orientation = LinearLayout.VERTICAL
        titles.setPadding(dp(8), 0, 0, 0)
        val tvTitle = TextView(this).apply {
            text = "OpenDiag"
            setTextColor(Color.WHITE)
            textSize = 18f
        }
        val tvSub = TextView(this).apply {
            text = if (ObdManager.ecuConnected) "Подключен к ЭБУ Ланос" else if (ObdManager.elmConnected) "ELM327 подключен" else "Нет подключения"
            setTextColor(Color.parseColor("#AAAAAA"))
            textSize = 12f
        }
        titles.addView(tvTitle); titles.addView(tvSub)
        bar.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val carIcon = TextView(this).apply {
            text = "🚗"
            textSize = 20f
            setPadding(dp(4), 0, dp(4), 0)
            setOnClickListener { renderOpenDiagScreen() }
        }
        val btIcon = TextView(this).apply {
            text = "❄"
            setTextColor(if (ObdManager.elmConnected) Color.parseColor("#2196F3") else Color.GRAY)
            textSize = 20f
            setPadding(dp(4), 0, dp(4), 0)
            setOnClickListener { chooseBluetoothDevice() }
        }
        val dots = TextView(this).apply {
            text = "⋮"
            setTextColor(Color.parseColor("#B0B0B0"))
            textSize = 24f
            setPadding(dp(6), 0, dp(2), 0)
            setOnClickListener { showMainMenu() }
        }
        bar.addView(carIcon); bar.addView(btIcon); bar.addView(dots)
        return bar
    }

    // === ВКЛАДКИ ОПЕНДИАГ ===
    private fun buildTabsBar(): LinearLayout {
        val tabs = LinearLayout(this)
        tabs.orientation = LinearLayout.HORIZONTAL
        tabs.setBackgroundColor(Color.parseColor("#111111"))
        val names = listOf("Информация", "Параметры", "Ошибки")
        names.forEachIndexed { idx, name ->
            val tv = TextView(this)
            tv.text = name
            tv.setTextColor(Color.WHITE)
            tv.textSize = 14f
            tv.gravity = Gravity.CENTER
            tv.setPadding(dp(4), dp(10), dp(4), dp(10))
            tv.setBackgroundColor(if (idx == currentTab) Color.parseColor("#3B3E42") else Color.parseColor("#1F2124"))
            tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            tv.setOnClickListener { currentTab = idx; renderOpenDiagScreen() }
            tabs.addView(tv)
        }
        return tabs
    }

    // === СТРОКА ПАРАМЕТРА С СЕРОЙ/КРАСНОЙ ЯЧЕЙКОЙ СПРАВА ===
    private fun makeOpenDiagRow(title: String, value: String, isAlert: Boolean): LinearLayout {
        val wrapper = LinearLayout(this)
        wrapper.orientation = LinearLayout.VERTICAL
        wrapper.setBackgroundColor(bgBlack)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(8), dp(5), dp(6), dp(5))

        val tvTitle = TextView(this)
        tvTitle.text = title
        tvTitle.setTextColor(Color.WHITE)
        tvTitle.textSize = 15f
        tvTitle.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        row.addView(tvTitle)

        val tvValue = TextView(this)
        tvValue.text = value
        tvValue.setTextColor(Color.WHITE)
        tvValue.textSize = 15f
        tvValue.gravity = Gravity.CENTER
        tvValue.setPadding(dp(10), dp(4), dp(10), dp(4))
        tvValue.minWidth = dp(74)
        tvValue.setBackgroundColor(if (isAlert) valueRed else valueGrey)
        row.addView(tvValue)

        wrapper.addView(row)

        val div = View(this)
        div.setBackgroundColor(dividerColor)
        div.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        wrapper.addView(div)
        return wrapper
    }

    // === ГЛАВНЫЙ ЭКРАН OPENDIAG ===
    private fun renderOpenDiagScreen() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(bgBlack)

        root.addView(buildTopBar())
        root.addView(buildTabsBar())

        val scroll = ScrollView(this)
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setBackgroundColor(bgBlack)

        when (currentTab) {
            0 -> {
                // Вкладка ИНФОРМАЦИЯ
                for (r in LanosDiagnostics.buildEcuParams()) {
                    list.addView(makeOpenDiagRow(r.title, r.value, r.isAlert))
                }
                val btn = Button(this).apply {
                    text = if (ObdManager.elmConnected) "Отключить ELM327" else "Подключить ELM327 v1.5"
                    setTextColor(Color.WHITE)
                    setBackgroundColor(if (ObdManager.elmConnected) Color.parseColor("#B71C1C") else Color.parseColor("#1976D2"))
                    setOnClickListener {
                        if (ObdManager.elmConnected) { ObdManager.disconnect(); renderOpenDiagScreen() }
                        else chooseBluetoothDevice()
                    }
                }
                list.addView(btn)
            }
            1 -> {
                // Вкладка ПАРАМЕТРЫ (как на скриншоте)
                for (r in LanosDiagnostics.buildParams()) {
                    list.addView(makeOpenDiagRow(r.title, r.value, r.isAlert))
                }
            }
            2 -> {
                // Вкладка ОШИБКИ
                list.addView(makeOpenDiagRow("Статус", ObdManager.dtcResultText.replace("\n", " "), ObdManager.dtcList.isNotEmpty()))
                val b1 = Button(this).apply {
                    text = "Считать ошибки (03)"
                    setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#3B3E42"))
                    setOnClickListener { ObdManager.readDtc(3) }
                }
                val b2 = Button(this).apply {
                    text = "Ожидающие (07)"
                    setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#3B3E42"))
                    setOnClickListener { ObdManager.readDtc(7) }
                }
                val b3 = Button(this).apply {
                    text = "Сбросить ошибки (04)"
                    setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#B71C1C"))
                    setOnClickListener { ObdManager.clearDtc() }
                }
                val tvDtc = TextView(this).apply {
                    text = ObdManager.dtcResultText + "\n\n" + ObdManager.freezeFrameText
                    setTextColor(Color.WHITE); textSize = 14f
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                }
                list.addView(b1); list.addView(b2); list.addView(b3); list.addView(tvDtc)
            }
        }

        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Нижние кнопки как в OpenDiag
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.setBackgroundColor(Color.parseColor("#0F0F0F"))
        bottom.setPadding(dp(4), dp(4), dp(4), dp(4))

        val btnEcu = Button(this).apply {
            text = "Параметры ЭБУ"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#3A3D42"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
            setOnClickListener { showTableDialog("Параметры ЭБУ", LanosDiagnostics.buildEcuParams()) }
        }
        val btnAdc = Button(this).apply {
            text = "Каналы АЦП"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#4A5560"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
            setOnClickListener { showTableDialog("Каналы АЦП", LanosDiagnostics.buildAdcChannels()) }
        }
        bottom.addView(btnEcu); bottom.addView(btnAdc)
        root.addView(bottom)

        container.removeAllViews()
        container.addView(root)
    }

    private fun showTableDialog(title: String, rows: List<LanosParamRow>) {
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setBackgroundColor(bgBlack)
        for (r in rows) list.addView(makeOpenDiagRow(r.title, r.value, r.isAlert))
        val scroll = ScrollView(this)
        scroll.addView(list)
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton("Закрыть", null)
            .show()
    }

    private fun showMainMenu() {
        val items = arrayOf(
            if (ObdManager.elmConnected) "Отключить ELM327" else "Подключить ELM327 v1.5",
            "Настройки порогов (красная зона)",
            "Параметры авто (бак/цена/объём)",
            "Запись данных CSV",
            "Выход"
        )
        AlertDialog.Builder(this)
            .setTitle("OpenDiag — Lanos 1.5 8V Euro-3")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> {
                        if (ObdManager.elmConnected) { ObdManager.disconnect(); renderOpenDiagScreen() }
                        else chooseBluetoothDevice()
                    }
                    1 -> showThresholdsDialog()
                    2 -> showCarParamsDialog()
                    3 -> toggleLogging()
                    4 -> finish()
                }
            }.show()
    }

    private fun showThresholdsDialog() {
        val etIdle = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText(LanosDiagnostics.normDesiredIdleMax.toString()) }
        val etInj = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText(LanosDiagnostics.normInjectionMsMax.toString()) }
        val etAir = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText(LanosDiagnostics.normAirMassMax.toString()) }
        val etCycle = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText(LanosDiagnostics.normCycleAirMax.toString()) }

        val lay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            addView(TextView(this@MainActivity).apply { text = "Желаемые обороты ХХ макс (об/мин):"; setTextColor(Color.WHITE) })
            addView(etIdle)
            addView(TextView(this@MainActivity).apply { text = "Длительность впрыска макс (мс):"; setTextColor(Color.WHITE) })
            addView(etInj)
            addView(TextView(this@MainActivity).apply { text = "Массовый расход воздуха макс (кг/ч):"; setTextColor(Color.WHITE) })
            addView(etAir)
            addView(TextView(this@MainActivity).apply { text = "Цикловой расход воздуха макс (мг/такт):"; setTextColor(Color.WHITE) })
            addView(etCycle)
        }
        AlertDialog.Builder(this)
            .setTitle("Пороги красной подсветки (Ланос)")
            .setView(lay)
            .setPositiveButton("Сохранить") { _, _ ->
                etIdle.text.toString().replace(',', '.').toDoubleOrNull()?.let { LanosDiagnostics.normDesiredIdleMax = it }
                etInj.text.toString().replace(',', '.').toDoubleOrNull()?.let { LanosDiagnostics.normInjectionMsMax = it }
                etAir.text.toString().replace(',', '.').toDoubleOrNull()?.let { LanosDiagnostics.normAirMassMax = it }
                etCycle.text.toString().replace(',', '.').toDoubleOrNull()?.let { LanosDiagnostics.normCycleAirMax = it }
                renderOpenDiagScreen()
            }
            .setNegativeButton("Отмена", null).show()
    }

    private fun showCarParamsDialog() {
        val etTank = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText(ObdManager.tankLiters.toInt().toString()) }
        val etPrice = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setText(ObdManager.fuelPrice.toString()) }
        val lay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            addView(TextView(this@MainActivity).apply { text = "Объём бака (л) — Ланос 50 л:"; setTextColor(Color.WHITE) })
            addView(etTank)
            addView(TextView(this@MainActivity).apply { text = "Цена топлива за 1 л:"; setTextColor(Color.WHITE) })
            addView(etPrice)
        }
        AlertDialog.Builder(this)
            .setTitle("Параметры автомобиля")
            .setView(lay)
            .setPositiveButton("Сохранить") { _, _ ->
                etTank.text.toString().toDoubleOrNull()?.let { ObdManager.tankLiters = it }
                etPrice.text.toString().replace(',', '.').toDoubleOrNull()?.let { ObdManager.fuelPrice = it }
                ObdManager.savePrefs(this)
                renderOpenDiagScreen()
            }
            .setNegativeButton("Отмена", null).show()
    }

    private fun toggleLogging() {
        if (ObdManager.isLogging) {
            ObdManager.stopLog(this)
            Toast.makeText(this, "Запись остановлена", Toast.LENGTH_SHORT).show()
        } else {
            val f = ObdManager.startLog(this)
            Toast.makeText(this, "Запись в ${f?.name ?: "CSV"}", Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("MissingPermission")
    private fun chooseBluetoothDevice() {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermsIfNeeded(); return
        }
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) { Toast.makeText(this, "Bluetooth не поддерживается", Toast.LENGTH_SHORT).show(); return }
        if (!adapter.isEnabled) { Toast.makeText(this, "Включите Bluetooth", Toast.LENGTH_SHORT).show(); return }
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
                renderOpenDiagScreen()
            }.show()
    }
}

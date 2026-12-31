package com.yoezequiel.moto

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.*
import org.json.JSONArray
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private companion object {
        const val EXPORT = 10
        const val IMPORT = 11
    }

    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private val tabs = listOf(
        "Inicio" to R.drawable.ic_home, "Tablero" to R.drawable.ic_gauge, "Mensajes" to R.drawable.ic_message,
        "Registro" to R.drawable.ic_flag, "Ajustes" to R.drawable.ic_settings,
    )
    private val tabViews = ArrayList<TextView>()
    private var tab = 0
    private var sendAs = 0
    private var draft = ""
    private var showTrips = false
    private var refresh: () -> Unit = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = SURFACE
        val root = column().apply { setBackgroundColor(BG); fitsSystemWindows = true }
        content = column().apply { setPadding(dp(16), dp(8), dp(16), dp(24)) }
        scroll = ScrollView(this).apply { addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val bar = LinearLayout(this).apply { setBackgroundColor(SURFACE) }
        tabs.forEachIndexed { index, (name, icon) ->
            val view = text(name, 11f, SECOND, MEDIUM).apply {
                gravity = Gravity.CENTER
                setCompoundDrawablesWithIntrinsicBounds(0, icon, 0, 0)
                compoundDrawablePadding = dp(4)
                setPadding(0, dp(10), 0, dp(10))
                background = ripple(null)
                setOnClickListener { show(index) }
            }
            tabViews.add(view)
            bar.addView(view, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        root.addView(bar)
        setContentView(root)
        tab = intent.getIntExtra("tab", 0)
        if (Bike.prefs(this).getBoolean("enabled", false)) BikeService.start(this)
    }

    override fun onResume() {
        super.onResume()
        Bike.restore(this)
        Bike.onChange = { refresh() }
        show(tab)
    }

    override fun onPause() {
        Bike.onChange = null
        super.onPause()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) = show(tab)

    private fun show(index: Int) {
        if (index != tab) scroll.scrollTo(0, 0)
        tab = index
        tabViews.forEachIndexed { i, v ->
            val color = if (i == index) TEXT else SECOND
            v.setTextColor(color)
            v.compoundDrawables[1]?.mutate()?.setTint(if (i == index) ACCENT else SECOND)
        }
        content.removeAllViews()
        refresh = {}
        // En el tablero la pantalla no se apaga
        if (index == 1) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        heading(if (index == 0) "Apache RTR 200 4V" else tabs[index].first)
        when (index) {
            0 -> home()
            1 -> dashboard()
            2 -> messages()
            3 -> records()
            else -> settings()
        }
        refresh()
    }

    // ---------- Inicio ----------

    private fun home() {
        val connection = card()
        val dot = View(this)
        val state = text("", 17f, TEXT, MEDIUM)
        connection.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(10) })
            addView(state)
        })
        val detail = text("", 13f, SECOND).apply { setPadding(0, dp(4), 0, dp(14)) }
        connection.addView(detail)
        val action = text("", 15f, TEXT, MEDIUM).apply { gravity = Gravity.CENTER; setPadding(0, dp(13), 0, dp(13)) }
        connection.addView(action)
        add(connection)

        pending()

        val fuel = card()
        val fuelValue = text("–", 15f, TEXT, MEDIUM)
        fuel.addView(pair("Gasolina", fuelValue))
        val fuelBar = FuelBar(this)
        fuel.addView(fuelBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        fuel.setOnClickListener { fixFuel() }
        add(fuel)

        val (odometer, service) = tiles("Odómetro", "Próximo aceite")

        val prefs = Bike.prefs(this)
        val parking = prefs.getString("parking", null)
        section("Accesos")
        val list = card(0)
        row(list, "Dónde dejé la moto", if (parking == null) "Se guarda al desconectarse" else "Guardado ${date(prefs.getLong("parkingTime", 0))}") { openParking() }
        row(list, "Navegar con Google Maps", "Las indicaciones aparecen en el tablero") { openMaps() }
        row(list, "Escribir en el tablero", "Manda un texto a la moto") { show(2) }
        add(list)

        refresh = {
            val t = Bike.telemetry
            val running = Bike.service != null
            state.text = if (Bike.connected) "Moto conectada" else if (running) "Buscando la moto" else "Desconectada"
            dot.background = oval(if (Bike.connected) OK else if (running) WARN else SECOND)
            detail.text = if (Bike.connected) "Avisos y navegación activos" + (t.rideMode?.let { " · " + Bike.modeName(this, it) } ?: "") else if (running) Bike.status else "Los avisos no llegarán al tablero"
            action.text = if (running) "Desconectar" else "Conectar"
            action.background = ripple(shape(if (running) Color.TRANSPARENT else ACCENT, if (running) LINE else ACCENT))
            action.setOnClickListener { if (running) disconnect() else connect() }
            fuelValue.text = Bike.fuelBars(this)?.let { "$it barras" } ?: "–"
            fuelBar.bars = Bike.fuelBars(this)
            odometer.text = km(t.odometerKm ?: prefs.getString("odometer", null)?.toDoubleOrNull())
            val target = prefs.getString("oilKm", "")!!.toIntOrNull()
            val now = t.odometerKm ?: prefs.getString("odometer", null)?.toDoubleOrNull()
            service.text = if (target == null || now == null) "Sin definir" else "${(target - now).toInt()} km"
            t.odometerKm?.let { prefs.edit().putString("odometer", it.toString()).apply() }
        }
    }

    /** Lo que falta configurar. Desaparece cuando todo está listo. */
    @SuppressLint("BatteryLife")
    private fun pending() {
        val steps = mutableListOf<Triple<String, String, () -> Unit>>()
        if (permissions().any { !granted(it) }) steps.add(Triple("Dar permisos", "Bluetooth, ubicación y llamadas") { requestPermissions(permissions(), 1) })
        if (!notificationAccess()) steps.add(Triple("Acceso a notificaciones", "Necesario para WhatsApp, llamadas y Maps") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        if (!getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) {
            steps.add(Triple("Quitar ahorro de batería", "Evita que el teléfono corte la conexión") {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            })
        }
        if (!Settings.canDrawOverlays(this)) {
            steps.add(Triple("Mostrar sobre otras apps", "Para contestar WhatsApp con el botón I") {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            })
        }
        if (steps.isEmpty()) return
        section("Falta configurar (${steps.size})")
        val list = card(0)
        steps.forEach { (name, why, action) -> row(list, name, why, WARN, action) }
        add(list)
    }

    // ---------- Tablero ----------

    private fun dashboard() {
        val gauge = Gauge(this)
        content.addView(gauge)
        val modeCard = card()
        val modeValue = text("–", 17f, TEXT, MEDIUM)
        modeCard.addView(pair("Modo de manejo", modeValue))
        modeCard.setOnClickListener { nameMode() }
        add(modeCard)
        val fuel = card()
        val fuelValue = text("–", 15f, TEXT, MEDIUM)
        fuel.addView(pair("Gasolina", fuelValue))
        val fuelBar = FuelBar(this)
        fuel.addView(fuelBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        fuel.setOnClickListener { fixFuel() }
        add(fuel)
        val (odometer, range) = tiles("Odómetro", "Autonomía")
        section("Este ciclo de la moto")
        val (average, top) = tiles("Velocidad media", "Velocidad máxima")
        val (sprint, service) = tiles("Mejor 0–60", "Servicio")
        section("Mis récords")
        val (recordSpeed, recordRpm) = tiles("Velocidad", "Revoluciones")
        link("Reiniciar mis récords") {
            Bike.prefs(this).edit().remove("recordSpeed").remove("recordRpm").apply()
            refresh()
        }
        val engine = text("", 13f, SECOND).apply { gravity = Gravity.CENTER }
        content.addView(engine)

        refresh = {
            val t = Bike.telemetry
            val prefs = Bike.prefs(this)
            gauge.show(t.rpm, t.speed, t.gear)
            modeValue.text = Bike.modeName(this, t.rideMode)
            fuelValue.text = Bike.fuelBars(this)?.let { "$it barras" } ?: "–"
            fuelBar.bars = Bike.fuelBars(this)
            odometer.text = km(t.odometerKm)
            range.text = t.distanceToEmpty?.let { "$it km" } ?: Bike.estimatedRange?.let { "~$it km" } ?: "–"
            average.text = t.averageSpeed?.let { "$it km/h" } ?: "–"
            top.text = t.topSpeed?.let { "$it km/h" } ?: "–"
            sprint.text = t.bestSprintSeconds?.let { "$it s" } ?: "–"
            service.text = t.serviceDue?.let { if (it == 0) "Al día" else "Pendiente" } ?: "–"
            recordSpeed.text = "${prefs.getInt("recordSpeed", 0)} km/h"
            recordRpm.text = "${prefs.getInt("recordRpm", 0)}"
            engine.text = if (Bike.connected) "Testigo de motor: ${t.engineWarning ?: "–"}" else "Conecta la moto para ver los datos en vivo"
        }
    }

    // ---------- Mensajes ----------

    private fun messages() {
        val screen = card().apply { background = shape(Color.BLACK, LINE); gravity = Gravity.CENTER }
        screen.addView(text("Vista previa", 11f, SECOND))
        val preview = text("", 22f, TEXT, android.graphics.Typeface.MONOSPACE).apply { setPadding(0, dp(14), 0, dp(14)) }
        screen.addView(preview)
        add(screen)

        val input = input("Escribe tu mensaje").apply { filters = arrayOf(InputFilter.LengthFilter(18)) }
        add(input)
        val counter = text("", 12f, SECOND).apply { gravity = Gravity.END }
        content.addView(counter)

        section("Mostrar como")
        val options = listOf("Llamada", "Mensaje", "Aviso")
        val segment = LinearLayout(this).apply { background = shape(SURFACE, LINE); setPadding(dp(4), dp(4), dp(4), dp(4)) }
        val chips = options.map { text(it, 14f, SECOND, MEDIUM).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10)) } }
        fun select(index: Int) {
            sendAs = index
            chips.forEachIndexed { i, v ->
                v.setTextColor(if (i == index) TEXT else SECOND)
                v.background = if (i == index) shape(LINE, LINE) else null
            }
        }
        chips.forEachIndexed { i, v ->
            v.setOnClickListener { select(i) }
            segment.addView(v, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        add(segment)
        select(sendAs)
        content.addView(text("“Aviso” todavía no está probado en tu tablero.", 12f, SECOND))

        val send = primary("Enviar a la moto") {
            val value = input.text.toString()
            val build: (String) -> ByteArray = when (sendAs) { 0 -> Protocol::caller; 1 -> Protocol::sms; else -> Protocol::alert }
            when {
                value.isBlank() -> toast("Escribe algo primero")
                !Bike.connected -> toast("La moto no está conectada")
                else -> { Bike.popup(build(value)); toast("Enviado") }
            }
        }

        section("Frases rápidas")
        listOf("Tu ex", "La policia", "Tu mama", "Baja la panza", "Se cayo una rueda", "NASA llamando", "Paga la moto", "Muy lento")
            .chunked(2).forEach { pair ->
                val line = LinearLayout(this)
                pair.forEach { phrase ->
                    val chip = text(phrase, 14f, TEXT).apply {
                        gravity = Gravity.CENTER
                        setPadding(dp(8), dp(12), dp(8), dp(12))
                        background = ripple(shape(SURFACE, LINE))
                        setOnClickListener { input.setText(phrase); input.setSelection(input.length()) }
                    }
                    line.addView(chip, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
                }
                content.addView(line)
            }

        fun update(value: String) {
            draft = value
            preview.text = value.ifBlank { "· · ·" }
            counter.text = "${value.length}/18 · sin tildes ni emojis"
        }
        input.addTextChangedListener(watcher(::update))
        input.setText(draft)
        update(draft)
        refresh = { send.alpha = if (Bike.connected) 1f else 0.45f }
    }

    // ---------- Registro: nafta y viajes ----------

    private fun records() {
        val segment = LinearLayout(this).apply { background = shape(SURFACE, LINE); setPadding(dp(4), dp(4), dp(4), dp(4)) }
        listOf("Nafta", "Viajes").forEachIndexed { i, name ->
            val active = (i == 1) == showTrips
            segment.addView(text(name, 14f, if (active) TEXT else SECOND, MEDIUM).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(10))
                if (active) background = shape(LINE, LINE)
                setOnClickListener { showTrips = i == 1; show(tab) }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        add(segment)
        if (showTrips) trips() else fuel()
    }

    private fun odometer() = Bike.telemetry.odometerKm ?: Bike.prefs(this).getString("odometer", null)?.toDoubleOrNull()

    private fun fuel() {
        val state = FuelStore.state(this)
        val refills = FuelStore.refills(this)
        val odo = odometer()
        val (range, since) = tiles("Autonomía estimada", "Desde la última carga")
        range.text = odo?.let { state.range(it) }?.let { "~$it km" } ?: "Aprendiendo"
        val lastFill = listOfNotNull(state.fillOdometer, refills.lastOrNull()?.odometer).maxOrNull()
        since.text = if (odo != null && lastFill != null) km(odo - lastFill) else "–"
        val (perBar, perLiter) = tiles("Km por barra", "Consumo real")
        perBar.text = state.kmPerBar?.let { km(it) } ?: "–"
        perLiter.text = consumption(refills)?.let { String.format(Locale.getDefault(), "%.1f km/l", it) } ?: "–"
        val month = java.util.Calendar.getInstance().apply { set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0) }.timeInMillis
        val (spent, today) = tiles("Gasto del mes", "Recorrido hoy")
        spent.text = String.format(Locale.getDefault(), "$ %,.0f", refills.filter { it.time >= month }.sumOf { it.cost })
        today.text = km(odo?.let { FuelStore.kmSince(this, 1, it) })
        val (week, thirty) = tiles("Últimos 7 días", "Últimos 30 días")
        week.text = km(odo?.let { FuelStore.kmSince(this, 7, it) })
        thirty.text = km(odo?.let { FuelStore.kmSince(this, 30, it) })

        val target = Bike.prefs(this).getString("oilKm", "")!!.toIntOrNull()
        val daily = odo?.let { FuelStore.kmPerDay(this, it) }
        if (odo != null && target != null && daily != null && daily > 0 && target > odo) {
            val days = ((target - odo) / daily).toInt()
            content.addView(text("Cambio de aceite en unos $days días, a tu ritmo actual.", 13f, SECOND))
        }
        content.addView(text("La estimación aprende cuando bajan al menos dos barras con la app conectada.", 12f, SECOND).apply { setPadding(0, dp(6), 0, 0) })

        primary("Anotar una carga") { addRefill() }
        if (refills.isNotEmpty()) {
            section("Cargas")
            refills.takeLast(15).reversed().forEach { r ->
                val card = card()
                card.addView(pair(date(r.time), text(String.format(Locale.getDefault(), "%.2f L", r.liters), 15f, TEXT, MEDIUM)))
                card.addView(text(String.format(Locale.getDefault(), "$ %,.0f · %s%s", r.cost, km(r.odometer), if (r.full) " · tanque lleno" else ""), 13f, SECOND))
                add(card)
            }
            link("Borrar la última carga") {
                FuelStore.setRefills(this, refills.dropLast(1))
                show(tab)
            }
        }
    }

    private fun addRefill() {
        val box = column().apply { setPadding(dp(24), dp(8), dp(24), 0) }
        fun number(hint: String, value: String = "") = input(hint).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(value)
            box.addView(this)
        }
        val liters = number("Litros cargados")
        val cost = number("Total pagado")
        val km = number("Odómetro (km)", odometer()?.let { String.format(Locale.US, "%.1f", it) } ?: "")
        val full = CheckBox(this).apply { text = "Llené el tanque"; setTextColor(TEXT); isChecked = true }
        box.addView(full)
        AlertDialog.Builder(this).setTitle("Nueva carga").setView(box)
            .setPositiveButton("Guardar") { _, _ ->
                fun value(e: EditText) = e.text.toString().replace(',', '.').toDoubleOrNull()
                val l = value(liters)
                val o = value(km)
                if (l == null || l <= 0 || o == null) return@setPositiveButton toast("Faltan los litros o el odómetro")
                FuelStore.setRefills(this, FuelStore.refills(this) + Refill(System.currentTimeMillis(), o, l, value(cost) ?: 0.0, full.isChecked))
                show(tab)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------- Viajes ----------

    private fun trips() {
        val prefs = Bike.prefs(this)
        val list = JSONArray(prefs.getString("trips", "[]"))
        val all = (0 until list.length()).map { list.getJSONObject(it) }
        val (count, distance) = tiles("Viajes", "Recorrido")
        count.text = "${all.size}"
        distance.text = km(all.sumOf { it.getDouble("km") })

        section("Última ubicación")
        val parking = card(0)
        row(parking, "Dónde dejé la moto", if (prefs.contains("parking")) "Guardado ${date(prefs.getLong("parkingTime", 0))}" else "Se guarda al desconectarse") { openParking() }
        add(parking)

        section("Historial")
        if (all.isEmpty()) {
            content.addView(text("Todavía no hay viajes. Se registran solos cuando ruedas con la moto conectada.", 14f, SECOND))
        }
        all.forEach { trip ->
            val card = card()
            card.addView(pair(date(trip.getLong("start")), text(km(trip.getDouble("km")), 15f, TEXT, MEDIUM)))
            card.addView(text("${trip.getInt("minutes")} min · máx. ${trip.getInt("maxSpeed")} km/h · ${trip.getInt("maxRpm")} rpm", 13f, SECOND).apply { setPadding(0, dp(6), 0, 0) })
            add(card)
        }
    }

    // ---------- Ajustes ----------

    private fun settings() {
        section("En el tablero")
        val names = card()
        field(names, "Tu nombre", "rider", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        field(names, "Apodo de la moto", "vehicle", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        names.addView(text("Se envían al conectar.", 12f, SECOND))
        add(names)

        section("Avisos")
        val alerts = card()
        toggle(alerts, "Llamadas", "Muestra quién llama", "calls", true)
        toggle(alerts, "Mensajes", "WhatsApp, SMS, Telegram y otros", "messages", true)
        toggle(alerts, "Navegación", "Indicaciones de Google Maps", "navigation", true)
        add(alerts)

        section("Respuesta automática")
        val reply = card()
        toggle(reply, "Responder mientras manejo", "Una vez cada 10 minutos por contacto", "autoReply", false)
        field(reply, "Texto", "replyText", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, "Voy manejando, te respondo luego.")
        add(reply)

        section("Mantenimiento")
        val care = card()
        field(care, "Próximo cambio de aceite (km del odómetro)", "oilKm", InputType.TYPE_CLASS_NUMBER)
        add(care)

        section("Conexión")
        val link = card(0)
        row(link, "Elegir moto", Bike.prefs(this).getString("address", null) ?: "Automática: la llamada TVS") { pickBike() }
        row(link, "Ajustes del teléfono para esta app", "Activa aquí el inicio automático") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        add(link)

        section("Mis datos")
        val data = card(0)
        row(data, "Exportar datos", "Guarda ajustes, viajes y cargas en un archivo") { exportData() }
        row(data, "Importar datos", "Reemplaza los datos actuales por los del archivo") { importData() }
        add(data)

        section("Experimental")
        val beta = card()
        toggle(beta, "Texto del mensaje", "Después del nombre", "preview", false)
        toggle(beta, "Canción que suena", "Al cambiar de tema", "music", false)
        add(beta)

        section("Probar flechas (200 m)")
        val symbols = listOf("↑", "↰", "↱", "↖", "↗", "↙", "↘", "⇖", "⇗", "↶", "↻", "⚑")
        Maps.arrows.entries.toList().withIndex().chunked(4).forEach { group ->
            val line = LinearLayout(this)
            group.forEach { (index, entry) ->
                val cell = column().apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(4), dp(10), dp(4), dp(10))
                    background = ripple(shape(SURFACE, LINE))
                    setOnClickListener {
                        if (Bike.connected) Bike.send(*Protocol.navigation(entry.value, 200, entry.key).toTypedArray())
                        else toast("La moto no está conectada")
                    }
                }
                cell.addView(text(symbols[index], 24f, TEXT).apply { gravity = Gravity.CENTER })
                cell.addView(text(entry.key, 10f, SECOND).apply { gravity = Gravity.CENTER; setLines(2) })
                line.addView(cell, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            content.addView(line)
        }
    }

    // ---------- Acciones ----------

    private fun nameMode() {
        val mode = Bike.telemetry.rideMode ?: return toast("Cambia de modo con el botón Mode para detectarlo")
        val names = arrayOf("Urban", "Sport", "Rain")
        AlertDialog.Builder(this).setTitle("¿Qué modo muestra el tablero ahora?")
            .setItems(names) { _, i ->
                Bike.prefs(this).edit().putString("mode$mode", names[i]).apply()
                refresh()
            }.show()
    }

    private fun fixFuel() {
        val raw = Bike.telemetry.fuelBars ?: return toast("Todavía no llegó el dato de la moto")
        AlertDialog.Builder(this).setTitle("¿Cuántas barras marca el tablero?")
            .setItems((0..8).map { "$it" }.toTypedArray()) { _, bars ->
                Bike.prefs(this).edit().putInt("fixRaw", raw).putInt("fixBars", bars).apply()
                refresh()
            }.show()
    }

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun permissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS,
        )
        if (Build.VERSION.SDK_INT >= 31) list.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        return list.toTypedArray()
    }

    private fun notificationAccess(): Boolean {
        val me = ComponentName(this, MotoNotifications::class.java).flattenToString()
        return Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty().contains(me)
    }

    private fun connect() {
        if (permissions().any { !granted(it) }) return requestPermissions(permissions(), 1)
        BikeService.start(this)
        content.postDelayed({ refresh() }, 300)
    }

    private fun disconnect() {
        startService(Intent(this, BikeService::class.java).setAction(BikeService.ACTION_STOP))
        content.postDelayed({ refresh() }, 900)
    }

    @SuppressLint("MissingPermission")
    private fun pickBike() {
        if (Build.VERSION.SDK_INT >= 31 && !granted(Manifest.permission.BLUETOOTH_CONNECT)) return requestPermissions(permissions(), 1)
        val devices = getSystemService(BluetoothManager::class.java).adapter?.bondedDevices?.toList().orEmpty()
        if (devices.isEmpty()) return startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        AlertDialog.Builder(this).setTitle("Elige tu moto")
            .setItems(devices.map { "${it.name}\n${it.address}" }.toTypedArray()) { _, i ->
                Bike.prefs(this).edit().putString("address", devices[i].address).apply()
                BikeService.start(this)
                show(tab)
            }.show()
    }

    private fun openParking() {
        val place = Bike.prefs(this).getString("parking", null) ?: return toast("Todavía no hay una ubicación guardada")
        open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$place?q=$place(Mi moto)")))
    }

    private fun openMaps() {
        val maps = packageManager.getLaunchIntentForPackage("com.google.android.apps.maps")
        open(maps ?: Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")))
    }

    private fun open(intent: Intent) {
        runCatching { startActivity(intent) }.onFailure { toast("No se pudo abrir") }
    }

    // ---------- Copia de datos ----------

    private fun exportData() {
        val name = "tablero-plus-" + java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json"
        startActivityForResult(
            Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, name),
            EXPORT,
        )
    }

    private fun importData() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), IMPORT)
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (result != RESULT_OK) return
        runCatching {
            if (request == EXPORT) {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.encode(Bike.prefs(this).all).toByteArray()) }
                toast("Datos exportados")
            } else if (request == IMPORT) {
                val values = Backup.decode(contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
                AlertDialog.Builder(this).setTitle("¿Reemplazar los datos actuales?")
                    .setMessage("Se cargarán los ajustes, viajes y cargas del archivo.")
                    .setPositiveButton("Reemplazar") { _, _ ->
                        Backup.restore(Bike.prefs(this), values)
                        Bike.telemetry = Telemetry()
                        Bike.restore(this)
                        show(tab)
                        toast("Datos importados")
                    }
                    .setNegativeButton("Cancelar", null).show()
            }
        }.onFailure { toast("No se pudo: ${it.message}") }
    }

    // ---------- Componentes ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun date(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))
    private fun km(value: Double?) = value?.let { String.format(Locale.getDefault(), "%,.1f km", it) } ?: "–"

    private fun text(value: String, size: Float, color: Int, face: android.graphics.Typeface? = null) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (face != null) typeface = face
    }

    private fun shape(fill: Int, border: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(12).toFloat()
        setStroke(dp(1), border)
    }

    private fun oval(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
    private fun ripple(base: GradientDrawable?) = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), base, if (base == null) oval(Color.WHITE) else null)

    private fun card(padding: Int = 16) = column().apply {
        background = shape(SURFACE, SURFACE)
        setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
    }

    private fun add(view: View) =
        content.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(4); bottomMargin = dp(8) })

    private fun heading(value: String) = content.addView(text(value, 24f, TEXT, MEDIUM).apply { setPadding(0, dp(16), 0, dp(14)) })

    private fun section(value: String) = content.addView(text(value, 13f, SECOND, MEDIUM).apply { setPadding(dp(2), dp(16), 0, dp(8)) })

    /** Etiqueta a la izquierda, valor a la derecha. */
    private fun pair(label: String, value: TextView) = LinearLayout(this).apply {
        addView(text(label, 14f, SECOND), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(value)
    }

    private fun tiles(left: String, right: String): Pair<TextView, TextView> {
        val line = LinearLayout(this)
        val values = listOf(left, right).mapIndexed { i, name ->
            val card = card(14)
            card.addView(text(name, 12f, SECOND))
            val value = text("–", 21f, TEXT, MEDIUM).apply { setPadding(0, dp(4), 0, 0) }
            card.addView(value)
            line.addView(card, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { if (i == 0) marginEnd = dp(4) else marginStart = dp(4) })
            value
        }
        add(line)
        return values[0] to values[1]
    }

    private fun row(parent: LinearLayout, name: String, detail: String, mark: Int? = null, action: () -> Unit) {
        if (parent.childCount > 0) parent.addView(View(this).apply { setBackgroundColor(LINE) }, LinearLayout.LayoutParams(MATCH_PARENT, 1).apply { marginStart = dp(16) })
        val line = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = ripple(shape(SURFACE, SURFACE))
            setOnClickListener { action() }
        }
        if (mark != null) line.addView(View(this).apply { background = oval(mark) }, LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(12) })
        val words = column()
        words.addView(text(name, 15f, TEXT, MEDIUM))
        words.addView(text(detail, 12f, SECOND).apply { setPadding(0, dp(2), 0, 0) })
        line.addView(words, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        line.addView(text("›", 22f, SECOND))
        parent.addView(line)
    }

    private fun primary(label: String, action: () -> Unit): TextView {
        val view = text(label, 15f, TEXT, MEDIUM).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(15), 0, dp(15))
            background = ripple(shape(ACCENT, ACCENT))
            setOnClickListener { action() }
        }
        content.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(16) })
        return view
    }

    private fun link(label: String, action: () -> Unit) = content.addView(text(label, 14f, ACCENT, MEDIUM).apply {
        gravity = Gravity.CENTER
        setPadding(0, dp(12), 0, dp(12))
        setOnClickListener { action() }
    })

    private fun watcher(changed: (String) -> Unit) = object : TextWatcher {
        override fun afterTextChanged(s: Editable) = changed(s.toString())
        override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) = Unit
        override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) = Unit
    }

    private fun input(hint: String) = EditText(this).apply {
        this.hint = hint
        textSize = 16f
        setTextColor(TEXT)
        setHintTextColor(SECOND)
        isSingleLine = true
        backgroundTintList = ColorStateList.valueOf(LINE)
    }

    private fun field(parent: LinearLayout, label: String, key: String, type: Int, hint: String = "") {
        parent.addView(text(label, 12f, SECOND))
        val view = input(hint).apply {
            inputType = type
            setText(Bike.prefs(this@MainActivity).getString(key, ""))
        }
        view.addTextChangedListener(watcher { Bike.prefs(this).edit().putString(key, it).apply() })
        parent.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8) })
    }

    private fun toggle(parent: LinearLayout, name: String, detail: String, key: String, default: Boolean) {
        val prefs = Bike.prefs(this)
        val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        val words = column()
        words.addView(text(name, 15f, TEXT, MEDIUM))
        words.addView(text(detail, 12f, SECOND))
        line.addView(words, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val checked = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val switch = Switch(this).apply {
            isChecked = prefs.getBoolean(key, default)
            thumbTintList = ColorStateList(checked, intArrayOf(TEXT, SECOND))
            trackTintList = ColorStateList(checked, intArrayOf(ACCENT, LINE))
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply() }
        }
        line.addView(switch)
        line.setOnClickListener { switch.toggle() }
        parent.addView(line)
    }
}

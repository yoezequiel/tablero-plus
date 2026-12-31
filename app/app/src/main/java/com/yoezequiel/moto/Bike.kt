package com.yoezequiel.moto

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Estado compartido entre el servicio, el lector de notificaciones y las pantallas. */
object Bike {
    val main = Handler(Looper.getMainLooper())
    @Volatile var telemetry = Telemetry()
    @Volatile var connected = false
    @Volatile var status = "Desconectada"
    @Volatile var missedCalls = 0
    @Volatile var estimatedRange: Int? = null
    var service: BikeService? = null

    private val version = MutableStateFlow(0L)
    /** Cambia cada vez que hay algo nuevo que mostrar. */
    val updates: StateFlow<Long> = version.asStateFlow()

    fun changed() = version.update { it + 1 }

    fun send(vararg packets: ByteArray) = main.post { service?.enqueue(*packets) }

    /** Aviso con prioridad sobre el mapa. */
    fun popup(packet: ByteArray) = main.post {
        MotoNotifications.instance?.popup(packet) ?: service?.enqueue(packet)
    }

    fun prefs(c: Context) = c.getSharedPreferences("moto", Context.MODE_PRIVATE)

    // La moto manda odómetro y récords solo una vez por contacto: hay que guardarlos
    fun remember(c: Context, t: Telemetry) {
        val e = prefs(c).edit()
        t.odometerKm?.let { e.putString("odometer", it.toString()) }
        t.bestSprintSeconds?.let { e.putString("sprint", it.toString()) }
        mapOf(
            "t.fuel" to t.fuelBars, "t.average" to t.averageSpeed, "t.top" to t.topSpeed, "t.range" to t.distanceToEmpty,
            "t.service" to t.serviceDue, "t.engine" to t.engineWarning, "t.mode" to t.rideMode,
        ).forEach { (k, v) -> if (v != null) e.putInt(k, v) }
        e.apply()
    }

    fun restore(c: Context) {
        if (telemetry.odometerKm != null) return
        val p = prefs(c)
        fun int(k: String) = if (p.contains(k)) p.getInt(k, 0) else null
        telemetry = telemetry.copy(
            odometerKm = p.getString("odometer", null)?.toDoubleOrNull(),
            bestSprintSeconds = p.getString("sprint", null)?.toDoubleOrNull(),
            fuelBars = int("t.fuel"), averageSpeed = int("t.average"), topSpeed = int("t.top"),
            distanceToEmpty = int("t.range"), serviceDue = int("t.service"), engineWarning = int("t.engine"),
            rideMode = int("t.mode"),
        )
    }

    /** Nombre que el usuario le puso a cada modo; la moto solo manda un número. */
    fun modeName(c: Context, mode: Int?): String =
        if (mode == null) "–" else prefs(c).getString("mode$mode", null) ?: "Modo $mode"

    /** Barras a mostrar: la corrección del usuario vale mientras la moto siga mandando el mismo dato. */
    fun fuelBars(c: Context): Int? {
        val raw = telemetry.fuelBars ?: return null
        val p = prefs(c)
        return if (p.getInt("fixRaw", -1) == raw) p.getInt("fixBars", raw) else raw
    }
}

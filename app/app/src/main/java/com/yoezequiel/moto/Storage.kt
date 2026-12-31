package com.yoezequiel.moto

import android.content.SharedPreferences

/** Lectura y escritura de lo que se conserva entre arranques. No guarda estado. */
object Storage {
    fun remember(p: SharedPreferences, t: Telemetry) {
        val e = p.edit()
        t.odometerKm?.let { e.putString("odometer", it.toString()) }
        t.bestSprintSeconds?.let { e.putString("sprint", it.toString()) }
        mapOf(
            "t.fuel" to t.fuelBars, "t.average" to t.averageSpeed, "t.top" to t.topSpeed, "t.range" to t.distanceToEmpty,
            "t.service" to t.serviceDue, "t.engine" to t.engineWarning, "t.mode" to t.rideMode,
        ).forEach { (k, v) -> if (v != null) e.putInt(k, v) }
        e.apply()
    }

    /** Completa [current] con lo guardado, si todavía no llegó nada de la moto. */
    fun restore(p: SharedPreferences, current: Telemetry): Telemetry {
        if (current.odometerKm != null) return current
        fun int(k: String) = if (p.contains(k)) p.getInt(k, 0) else null
        return current.copy(
            odometerKm = p.getString("odometer", null)?.toDoubleOrNull(),
            bestSprintSeconds = p.getString("sprint", null)?.toDoubleOrNull(),
            fuelBars = int("t.fuel"), averageSpeed = int("t.average"), topSpeed = int("t.top"),
            distanceToEmpty = int("t.range"), serviceDue = int("t.service"), engineWarning = int("t.engine"),
            rideMode = int("t.mode"),
        )
    }

    /** Nombre que el usuario le puso a cada modo; la moto solo manda un número. */
    fun modeName(p: SharedPreferences, mode: Int?): String =
        if (mode == null) "–" else p.getString("mode$mode", null) ?: "Modo $mode"

    /** Barras a mostrar: la corrección del usuario vale mientras la moto siga mandando el mismo dato. */
    fun fuelBars(p: SharedPreferences, raw: Int?): Int? =
        if (raw != null && p.getInt("fixRaw", -1) == raw) p.getInt("fixBars", raw) else raw
}

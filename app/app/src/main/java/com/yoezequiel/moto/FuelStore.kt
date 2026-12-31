package com.yoezequiel.moto

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Guarda el estado de la nafta, las cargas y el odómetro de cada día. */
object FuelStore {
    fun state(p: SharedPreferences): FuelState {
        val o = JSONObject(p.getString("fuel", "{}")!!)
        fun number(k: String) = if (o.has(k)) o.getDouble(k) else null
        val samples = o.optJSONArray("samples") ?: JSONArray()
        return FuelState(
            level = number("level")?.toInt(), candidate = number("candidate")?.toInt(),
            candidateSince = o.optLong("since"), dropOdometer = number("drop"), fillOdometer = number("fill"),
            samples = (0 until samples.length()).map { samples.getDouble(it) },
        )
    }

    private fun save(p: SharedPreferences, s: FuelState) {
        val o = JSONObject().putOpt("level", s.level).putOpt("candidate", s.candidate).put("since", s.candidateSince)
            .putOpt("drop", s.dropOdometer).putOpt("fill", s.fillOdometer).put("samples", JSONArray(s.samples))
        p.edit().putString("fuel", o.toString()).apply()
    }

    /** Se llama con cada dato de la moto. Devuelve la autonomía estimada. */
    fun update(prefs: SharedPreferences, t: Telemetry, warnLow: () -> Unit): Int? {
        val odometer = t.odometerKm ?: return null
        val old = state(prefs)
        val new = t.fuelBars?.let { old.update(it, odometer, System.currentTimeMillis()) } ?: old
        if (new != old) save(prefs, new)
        recordDay(prefs, odometer)
        if (new.fillOdometer != old.fillOdometer) prefs.edit().putBoolean("lowWarned", false).apply()
        val range = new.range(odometer)
        if (range != null && range <= LOW_KM && !prefs.getBoolean("lowWarned", false)) {
            prefs.edit().putBoolean("lowWarned", true).apply()
            warnLow()
        }
        return range
    }

    private fun day(back: Int = 0): String {
        val d = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -back) }
        return "%04d-%02d-%02d".format(d.get(Calendar.YEAR), d.get(Calendar.MONTH) + 1, d.get(Calendar.DAY_OF_MONTH))
    }

    private fun days(p: SharedPreferences) = JSONObject(p.getString("days", "{}")!!)

    // Se guarda el primer odómetro visto cada día
    private fun recordDay(p: SharedPreferences, odometer: Double) {
        val days = days(p)
        if (days.has(day())) return
        // lo rodado sin la app desde el último día conocido no cuenta como "hoy"
        days.put(day(), odometer)
        p.edit().putString("days", days.toString()).apply()
    }

    /** Km de los últimos [span] días (1 = hoy). */
    fun kmSince(p: SharedPreferences, span: Int, odometer: Double): Double? {
        val days = days(p)
        val from = (span - 1 downTo 0).firstOrNull { days.has(day(it)) }?.let { days.getDouble(day(it)) }
        return from?.let { odometer - it }
    }

    /** Promedio diario de los últimos 30 días, si hay al menos una semana de datos. */
    fun kmPerDay(p: SharedPreferences, odometer: Double): Double? {
        val days = days(p)
        val back = (30 downTo 7).firstOrNull { days.has(day(it)) } ?: return null
        return (odometer - days.getDouble(day(back))) / back
    }

    fun refills(p: SharedPreferences): List<Refill> {
        val a = JSONArray(p.getString("refills", "[]"))
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            Refill(it.getLong("time"), it.getDouble("odo"), it.getDouble("liters"), it.getDouble("cost"), it.getBoolean("full"))
        }
    }

    fun setRefills(p: SharedPreferences, list: List<Refill>) {
        val a = JSONArray()
        list.takeLast(200).forEach {
            a.put(JSONObject().put("time", it.time).put("odo", it.odometer).put("liters", it.liters).put("cost", it.cost).put("full", it.full))
        }
        p.edit().putString("refills", a.toString()).apply()
    }

    private const val LOW_KM = 40
}

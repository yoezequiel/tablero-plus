package com.yoezequiel.moto

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Bitácora de viajes y récords propios (se pueden reiniciar sin tocar la moto). */
class Trips(private val context: Context) {
    private var start = 0L
    private var startOdometer = 0.0
    private var maxSpeed = 0
    private var maxRpm = 0

    fun update(t: Telemetry) {
        val speed = t.speed ?: return
        val odometer = t.odometerKm
        if (start == 0L) {
            if (speed < 5 || odometer == null) return
            start = System.currentTimeMillis()
            startOdometer = odometer
            maxSpeed = 0
            maxRpm = 0
        }
        maxSpeed = maxOf(maxSpeed, speed)
        maxRpm = maxOf(maxRpm, t.rpm ?: 0)
        val p = Bike.prefs(context)
        if (speed > p.getInt("recordSpeed", 0)) p.edit().putInt("recordSpeed", speed).apply()
        if ((t.rpm ?: 0) > p.getInt("recordRpm", 0)) p.edit().putInt("recordRpm", t.rpm!!).apply()
    }

    fun finish(t: Telemetry) {
        if (start == 0L) return
        val km = (t.odometerKm ?: startOdometer) - startOdometer
        val trip = JSONObject()
            .put("start", start)
            .put("minutes", (System.currentTimeMillis() - start) / 60000)
            .put("km", km)
            .put("maxSpeed", maxSpeed)
            .put("maxRpm", maxRpm)
        start = 0L
        val old = JSONArray(Bike.prefs(context).getString("trips", "[]"))
        val list = JSONArray().put(trip)
        for (i in 0 until minOf(old.length(), 49)) list.put(old.get(i))
        Bike.prefs(context).edit().putString("trips", list.toString()).apply()
    }
}

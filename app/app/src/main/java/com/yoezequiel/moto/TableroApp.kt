package com.yoezequiel.moto

import android.app.Application
import android.content.Context

class TableroApp : Application() {
    val store = BikeStore()

    override fun onCreate() {
        super.onCreate()
        // La moto manda odómetro y récords una vez por contacto: se parte de lo último guardado
        store.update { copy(telemetry = Storage.restore(prefs, telemetry)) }
    }
}

val Context.bikeStore: BikeStore get() = (applicationContext as TableroApp).store
val Context.prefs get() = getSharedPreferences("moto", Context.MODE_PRIVATE)

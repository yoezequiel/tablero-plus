package com.yoezequiel.moto.ui

import android.content.Context
import android.content.Intent
import com.yoezequiel.moto.BikeService

/** Lo único que las pantallas le piden al servicio; así el ViewModel se prueba sin Android. */
interface BikeController {
    fun connect()
    fun disconnect()
}

class ServiceController(private val context: Context) : BikeController {
    override fun connect() = BikeService.start(context)
    override fun disconnect() {
        context.startService(Intent(context, BikeService::class.java).setAction(BikeService.ACTION_STOP))
    }
}

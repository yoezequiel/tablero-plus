package com.yoezequiel.moto

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Foto del momento. Es inmutable: cada cambio produce una nueva. */
data class Live(
    val telemetry: Telemetry = Telemetry(),
    val running: Boolean = false,
    val connected: Boolean = false,
    val status: String = "Desconectada",
    val estimatedRange: Int? = null,
    val missedCalls: Int = 0,
    val callActive: Boolean = false,
    /** El lector de notificaciones está activo y decide qué aviso tiene prioridad. */
    val listening: Boolean = false,
)

enum class CallButton { SHORT, LONG }

/**
 * Punto de encuentro entre el servicio Bluetooth, el lector de notificaciones y las pantallas.
 * Nadie guarda referencias a otro componente: se publica estado y mensajes.
 * Hay una sola instancia, propiedad de [TableroApp].
 */
class BikeStore {
    private val state = MutableStateFlow(Live())
    val live: StateFlow<Live> = state.asStateFlow()

    private val outgoing = events<List<ByteArray>>()
    private val alerts = events<ByteArray>()
    private val presses = events<CallButton>()

    /** Paquetes para escribir en la moto. Sin conexión en marcha, se descartan. */
    val commands: SharedFlow<List<ByteArray>> = outgoing.asSharedFlow()
    /** Avisos temporales, que no deben tapar una llamada. */
    val popups: SharedFlow<ByteArray> = alerts.asSharedFlow()
    val buttons: SharedFlow<CallButton> = presses.asSharedFlow()

    fun update(change: Live.() -> Live) = state.update { it.change() }
    fun send(vararg packets: ByteArray) { outgoing.tryEmit(packets.toList()) }
    fun popup(packet: ByteArray) { alerts.tryEmit(packet) }
    fun press(button: CallButton) { presses.tryEmit(button) }

    private fun <T> events() = MutableSharedFlow<T>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
}

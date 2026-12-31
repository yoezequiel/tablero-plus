package com.yoezequiel.moto.ui

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yoezequiel.moto.Backup
import com.yoezequiel.moto.BikeStore
import com.yoezequiel.moto.Live
import com.yoezequiel.moto.Storage
import com.yoezequiel.moto.bikeStore
import com.yoezequiel.moto.prefs
import com.yoezequiel.moto.FuelState
import com.yoezequiel.moto.FuelStore
import com.yoezequiel.moto.Refill
import com.yoezequiel.moto.Telemetry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.InputStream
import java.io.OutputStream
import java.util.Calendar

data class Trip(val start: Long, val minutes: Int, val km: Double, val maxSpeed: Int, val maxRpm: Int)

/** Todo lo que sale de lo guardado en el teléfono. Solo se recalcula cuando cambia. */
data class Stored(
    val odometer: Double? = null,
    val fuel: FuelState = FuelState(),
    val refills: List<Refill> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val kmToday: Double? = null,
    val kmWeek: Double? = null,
    val kmMonth: Double? = null,
    val kmPerDay: Double? = null,
    val spentThisMonth: Double = 0.0,
    val oilKm: Int? = null,
    val parking: String? = null,
    val parkingTime: Long = 0,
    val recordSpeed: Int = 0,
    val recordRpm: Int = 0,
    val address: String? = null,
)

data class UiState(
    val telemetry: Telemetry = Telemetry(),
    val connected: Boolean = false,
    val running: Boolean = false,
    val status: String = "",
    val fuelBars: Int? = null,
    val rideMode: String = "–",
    val estimatedRange: Int? = null,
    val stored: Stored = Stored(),
) {
    val odometer: Double? get() = telemetry.odometerKm ?: stored.odometer
}

class MainViewModel(
    val prefs: SharedPreferences,
    private val store: BikeStore,
    private val bike: BikeController,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val notices = Channel<String>(Channel.BUFFERED)
    /** Mensajes cortos para mostrar una sola vez. */
    val messages = notices.receiveAsFlow()

    private val preferenceChanges = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(Unit) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(Unit)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val state = combine(store.live, preferenceChanges.conflate().map { readStored() }, ::snapshot)
        .conflate()
        .flowOn(computation)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    private fun snapshot(live: Live, stored: Stored) = UiState(
        telemetry = live.telemetry,
        connected = live.connected,
        running = live.running,
        status = live.status,
        fuelBars = Storage.fuelBars(prefs, live.telemetry.fuelBars),
        rideMode = Storage.modeName(prefs, live.telemetry.rideMode),
        estimatedRange = live.estimatedRange,
        stored = stored,
    )

    private fun readStored(): Stored {
        val odometer = prefs.getString("odometer", null)?.toDoubleOrNull()
        val refills = FuelStore.refills(prefs)
        val trips = JSONArray(prefs.getString("trips", "[]"))
        val month = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        }.timeInMillis
        return Stored(
            odometer = odometer,
            fuel = FuelStore.state(prefs),
            refills = refills,
            trips = (0 until trips.length()).map { trips.getJSONObject(it) }.map {
                Trip(it.getLong("start"), it.getInt("minutes"), it.getDouble("km"), it.getInt("maxSpeed"), it.getInt("maxRpm"))
            },
            kmToday = odometer?.let { FuelStore.kmSince(prefs, 1, it) },
            kmWeek = odometer?.let { FuelStore.kmSince(prefs, 7, it) },
            kmMonth = odometer?.let { FuelStore.kmSince(prefs, 30, it) },
            kmPerDay = odometer?.let { FuelStore.kmPerDay(prefs, it) },
            spentThisMonth = refills.filter { it.time >= month }.sumOf { it.cost },
            oilKm = prefs.getString("oilKm", "")?.toIntOrNull(),
            parking = prefs.getString("parking", null),
            parkingTime = prefs.getLong("parkingTime", 0),
            recordSpeed = prefs.getInt("recordSpeed", 0),
            recordRpm = prefs.getInt("recordRpm", 0),
            address = prefs.getString("address", null),
        )
    }

    fun connect() = bike.connect()

    fun disconnect() = bike.disconnect()

    fun send(vararg packets: ByteArray) = store.send(*packets)

    fun popup(packet: ByteArray) = store.popup(packet)

    fun edit(change: SharedPreferences.Editor.() -> Unit) = prefs.edit().apply(change).apply()

    fun chooseBike(address: String) {
        edit { putString("address", address) }
        connect()
    }

    fun addRefill(refill: Refill) = FuelStore.setRefills(prefs, FuelStore.refills(prefs) + refill)

    fun removeLastRefill() = FuelStore.setRefills(prefs, FuelStore.refills(prefs).dropLast(1))

    fun export(open: () -> OutputStream) = viewModelScope.launch {
        runCatching {
            withContext(io) { open().use { it.write(Backup.encode(prefs.all).toByteArray()) } }
        }.onSuccess { notify("Datos exportados") }.onFailure { notify("No se pudo: ${it.message}") }
    }

    /** Lee y valida el archivo; no cambia nada hasta que se confirme. */
    fun readBackup(open: () -> InputStream, onRead: (Map<String, Any>) -> Unit) = viewModelScope.launch {
        runCatching {
            withContext(io) { Backup.decode(open().use { it.readBytes().decodeToString() }) }
        }.onSuccess(onRead).onFailure { notify("No se pudo: ${it.message}") }
    }

    fun restore(values: Map<String, Any>) = viewModelScope.launch {
        withContext(io) { Backup.restore(prefs, values) }
        store.update { copy(telemetry = Storage.restore(prefs, Telemetry())) }
        notify("Datos importados")
    }

    fun notify(message: String) {
        notices.trySend(message)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                MainViewModel(app.prefs, app.bikeStore, ServiceController(app))
            }
        }
    }
}

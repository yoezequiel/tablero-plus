package com.yoezequiel.moto.ui

import android.app.Application
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yoezequiel.moto.Backup
import com.yoezequiel.moto.Bike
import com.yoezequiel.moto.BikeService
import com.yoezequiel.moto.FuelState
import com.yoezequiel.moto.FuelStore
import com.yoezequiel.moto.Refill
import com.yoezequiel.moto.Telemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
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

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val prefs: SharedPreferences = Bike.prefs(app)

    private val preferenceChanges = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(Unit) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(Unit)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val state = combine(Bike.updates, preferenceChanges.conflate().map { readStored() }) { _, stored -> snapshot(stored) }
        .conflate()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    private fun snapshot(stored: Stored) = UiState(
        telemetry = Bike.telemetry,
        connected = Bike.connected,
        running = Bike.service != null,
        status = Bike.status,
        fuelBars = Bike.fuelBars(getApplication()),
        rideMode = Bike.modeName(getApplication(), Bike.telemetry.rideMode),
        estimatedRange = Bike.estimatedRange,
        stored = stored,
    )

    private fun readStored(): Stored {
        val c = getApplication<Application>()
        val odometer = Bike.telemetry.odometerKm ?: prefs.getString("odometer", null)?.toDoubleOrNull()
        val refills = FuelStore.refills(c)
        val trips = JSONArray(prefs.getString("trips", "[]"))
        val month = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        }.timeInMillis
        return Stored(
            odometer = odometer,
            fuel = FuelStore.state(c),
            refills = refills,
            trips = (0 until trips.length()).map { trips.getJSONObject(it) }.map {
                Trip(it.getLong("start"), it.getInt("minutes"), it.getDouble("km"), it.getInt("maxSpeed"), it.getInt("maxRpm"))
            },
            kmToday = odometer?.let { FuelStore.kmSince(c, 1, it) },
            kmWeek = odometer?.let { FuelStore.kmSince(c, 7, it) },
            kmMonth = odometer?.let { FuelStore.kmSince(c, 30, it) },
            kmPerDay = odometer?.let { FuelStore.kmPerDay(c, it) },
            spentThisMonth = refills.filter { it.time >= month }.sumOf { it.cost },
            oilKm = prefs.getString("oilKm", "")?.toIntOrNull(),
            parking = prefs.getString("parking", null),
            parkingTime = prefs.getLong("parkingTime", 0),
            recordSpeed = prefs.getInt("recordSpeed", 0),
            recordRpm = prefs.getInt("recordRpm", 0),
            address = prefs.getString("address", null),
        )
    }

    fun refresh() {
        Bike.restore(getApplication())
        Bike.changed()
    }

    fun connect() {
        BikeService.start(getApplication())
        refreshSoon(300)
    }

    fun disconnect() {
        val c = getApplication<Application>()
        c.startService(Intent(c, BikeService::class.java).setAction(BikeService.ACTION_STOP))
        refreshSoon(900)
    }

    // El servicio tarda un momento en arrancar o detenerse
    private fun refreshSoon(millis: Long) = viewModelScope.launch {
        delay(millis)
        Bike.changed()
    }

    fun edit(change: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(change).apply()
        Bike.changed()
    }

    fun chooseBike(address: String) {
        edit { putString("address", address) }
        connect()
    }

    fun addRefill(refill: Refill) = setRefills(FuelStore.refills(getApplication()) + refill)

    fun removeLastRefill() = setRefills(FuelStore.refills(getApplication()).dropLast(1))

    private fun setRefills(list: List<Refill>) = FuelStore.setRefills(getApplication(), list)

    fun export(uri: Uri) = viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!
                    .use { it.write(Backup.encode(prefs.all).toByteArray()) }
            }
        }.onSuccess { toast("Datos exportados") }.onFailure { toast("No se pudo: ${it.message}") }
    }

    /** Lee y valida el archivo; no cambia nada hasta que se confirme. */
    fun readBackup(uri: Uri, onRead: (Map<String, Any>) -> Unit) = viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                Backup.decode(getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
            }
        }.onSuccess(onRead).onFailure { toast("No se pudo: ${it.message}") }
    }

    fun restore(values: Map<String, Any>) = viewModelScope.launch {
        withContext(Dispatchers.IO) { Backup.restore(prefs, values) }
        Bike.telemetry = Telemetry()
        refresh()
        toast("Datos importados")
    }

    fun toast(message: String) = Toast.makeText(getApplication(), message, Toast.LENGTH_SHORT).show()
}

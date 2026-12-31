package com.yoezequiel.moto.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yoezequiel.moto.Refill
import com.yoezequiel.moto.consumption
import java.util.Locale

@Composable
fun RecordsScreen(state: UiState, vm: MainViewModel) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    Segmented(listOf("Nafta", "Viajes"), view) { view = it }
    if (view == 0) FuelRecords(state, vm) else TripRecords(state, vm)
}

@Composable
private fun FuelRecords(state: UiState, vm: MainViewModel) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val stored = state.stored
    val odometer = state.odometer
    val refills = stored.refills
    val lastFill = listOfNotNull(stored.fuel.fillOdometer, refills.lastOrNull()?.odometer).maxOrNull()

    Tiles(
        "Autonomía estimada" to (odometer?.let { stored.fuel.range(it) }?.let { "~$it km" } ?: "Aprendiendo"),
        "Desde la última carga" to if (odometer != null && lastFill != null) km(odometer - lastFill) else "–",
    )
    Tiles(
        "Km por barra" to (stored.fuel.kmPerBar?.let { km(it) } ?: "–"),
        "Consumo real" to (consumption(refills)?.let { String.format(Locale.getDefault(), "%.1f km/l", it) } ?: "–"),
    )
    Tiles("Gasto del mes" to money(stored.spentThisMonth), "Recorrido hoy" to km(stored.kmToday))
    Tiles("Últimos 7 días" to km(stored.kmWeek), "Últimos 30 días" to km(stored.kmMonth))

    val oil = stored.oilKm
    val daily = stored.kmPerDay
    if (odometer != null && oil != null && daily != null && daily > 0 && oil > odometer) {
        Note("Cambio de aceite en unos ${((oil - odometer) / daily).toInt()} días, a tu ritmo actual.")
    }
    Note("La estimación aprende cuando bajan al menos dos barras con la app conectada.")
    PrimaryButton("Anotar una carga") { adding = true }

    if (refills.isNotEmpty()) {
        Section("Cargas")
        refills.takeLast(15).reversed().forEach { r ->
            Card {
                LabelValue(date(r.time), String.format(Locale.getDefault(), "%.2f L", r.liters))
                Note("${money(r.cost)} · ${km(r.odometer)}${if (r.full) " · tanque lleno" else ""}")
            }
        }
        LinkButton("Borrar la última carga") { vm.removeLastRefill() }
    }
    if (adding) RefillDialog(odometer, vm) { adding = false }
}

@Composable
private fun RefillDialog(odometer: Double?, vm: MainViewModel, onDismiss: () -> Unit) {
    var liters by rememberSaveable { mutableStateOf("") }
    var cost by rememberSaveable { mutableStateOf("") }
    var distance by rememberSaveable { mutableStateOf(odometer?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()) }
    var full by remember { mutableStateOf(true) }
    fun number(value: String) = value.replace(',', '.').toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva carga") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                OutlinedTextField(liters, { liters = it }, label = { Text("Litros cargados") }, keyboardOptions = keyboard, singleLine = true)
                OutlinedTextField(cost, { cost = it }, label = { Text("Total pagado") }, keyboardOptions = keyboard, singleLine = true)
                OutlinedTextField(distance, { distance = it }, label = { Text("Odómetro (km)") }, keyboardOptions = keyboard, singleLine = true)
                Row(Modifier.clickable { full = !full }.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(full, { full = it })
                    Text("Llené el tanque")
                }
            }
        },
        confirmButton = {
            TextButton({
                val l = number(liters)
                val o = number(distance)
                if (l == null || l <= 0 || o == null) vm.notify("Faltan los litros o el odómetro")
                else {
                    vm.addRefill(Refill(System.currentTimeMillis(), o, l, number(cost) ?: 0.0, full))
                    onDismiss()
                }
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun TripRecords(state: UiState, vm: MainViewModel) {
    val context = LocalContext.current
    val stored = state.stored
    Tiles("Viajes" to "${stored.trips.size}", "Recorrido" to km(stored.trips.sumOf { it.km }))

    Section("Última ubicación")
    Card(padding = 0) {
        NavRow("Dónde dejé la moto", if (stored.parking == null) "Se guarda al desconectarse" else "Guardado ${date(stored.parkingTime)}") {
            context.openParking(vm, stored.parking)
        }
    }

    Section("Historial")
    if (stored.trips.isEmpty()) Note("Todavía no hay viajes. Se registran solos cuando ruedas con la moto conectada.")
    stored.trips.forEach { trip ->
        Card {
            LabelValue(date(trip.start), km(trip.km))
            Note("${trip.minutes} min · máx. ${trip.maxSpeed} km/h · ${trip.maxRpm} rpm", Modifier.padding(top = 6.dp))
        }
    }
}

package com.yoezequiel.moto.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp

private val MODES = listOf("Urban", "Sport", "Rain")

@Composable
fun DashboardScreen(state: UiState, vm: MainViewModel) {
    // En el tablero la pantalla no se apaga
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    var naming by remember { mutableStateOf(false) }
    val t = state.telemetry

    Tachometer(t.rpm, t.speed, t.gear)
    Card(onClick = {
        if (t.rideMode == null) vm.notify("Cambia de modo con el botón Mode para detectarlo") else naming = true
    }) { LabelValue("Modo de manejo", state.rideMode) }
    FuelCard(state, vm)
    Tiles(
        "Odómetro" to km(t.odometerKm),
        "Autonomía" to (t.distanceToEmpty?.let { "$it km" } ?: state.estimatedRange?.let { "~$it km" } ?: "–"),
    )

    Section("Este ciclo de la moto")
    Tiles("Velocidad media" to (t.averageSpeed?.let { "$it km/h" } ?: "–"), "Velocidad máxima" to (t.topSpeed?.let { "$it km/h" } ?: "–"))
    Tiles(
        "Mejor 0–60" to (t.bestSprintSeconds?.let { "$it s" } ?: "–"),
        "Servicio" to (t.serviceDue?.let { if (it == 0) "Al día" else "Pendiente" } ?: "–"),
    )

    Section("Mis récords")
    Tiles("Velocidad" to "${state.stored.recordSpeed} km/h", "Revoluciones" to "${state.stored.recordRpm}")
    LinkButton("Reiniciar mis récords") { vm.edit { remove("recordSpeed").remove("recordRpm") } }

    Text(
        if (state.connected) "Testigo de motor: ${t.engineWarning ?: "–"}" else "Conecta la moto para ver los datos en vivo",
        Modifier.fillMaxWidth(), Muted, 13.sp, textAlign = TextAlign.Center,
    )

    val mode = t.rideMode
    if (naming && mode != null) {
        ChoiceDialog("¿Qué modo muestra el tablero ahora?", MODES, { naming = false }) { i ->
            vm.edit { putString("mode$mode", MODES[i]) }
        }
    }
}

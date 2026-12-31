package com.yoezequiel.moto.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ChoiceDialog(title: String, options: List<String>, onDismiss: () -> Unit, onChoose: (Int) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            options.forEachIndexed { i, option ->
                Text(option, Modifier.fillMaxWidth().clickable { onDismiss(); onChoose(i) }.padding(vertical = 14.dp))
            }
        }
    },
    confirmButton = { TextButton(onDismiss) { Text("Cancelar") } },
)

@Composable
fun FuelFixDialog(vm: MainViewModel, raw: Int?, onDismiss: () -> Unit) =
    ChoiceDialog("¿Cuántas barras marca el tablero?", (0..8).map { "$it" }, onDismiss) { bars ->
        if (raw != null) vm.edit { putInt("fixRaw", raw).putInt("fixBars", bars) }
    }

/** Tarjeta de gasolina; al tocarla se puede corregir el número de barras. */
@Composable
fun FuelCard(state: UiState, vm: MainViewModel) {
    var fixing by remember { mutableStateOf(false) }
    Card(onClick = {
        if (state.telemetry.fuelBars == null) vm.notify("Todavía no llegó el dato de la moto") else fixing = true
    }) {
        LabelValue("Gasolina", state.fuelBars?.let { "$it barras" } ?: "–")
        FuelBar(state.fuelBars, Modifier.padding(top = 12.dp))
    }
    if (fixing) FuelFixDialog(vm, state.telemetry.fuelBars) { fixing = false }
}

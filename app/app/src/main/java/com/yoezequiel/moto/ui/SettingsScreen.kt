package com.yoezequiel.moto.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoezequiel.moto.Maps
import com.yoezequiel.moto.Protocol
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ARROW_SYMBOLS = listOf("↑", "↰", "↱", "↖", "↗", "↙", "↘", "⇖", "⇗", "↶", "↻", "⚑")

@Composable
private fun Field(vm: MainViewModel, label: String, key: String, keyboard: KeyboardOptions, hint: String = "") {
    var value by remember(key) { mutableStateOf(vm.prefs.getString(key, "").orEmpty()) }
    OutlinedTextField(
        value, { value = it; vm.edit { putString(key, it) } }, Modifier.fillMaxWidth().padding(bottom = 4.dp),
        label = { Text(label) }, placeholder = { Text(hint) }, keyboardOptions = keyboard, singleLine = true,
    )
}

@Composable
private fun Toggle(vm: MainViewModel, title: String, detail: String, key: String, default: Boolean) {
    var checked by remember(key) { mutableStateOf(vm.prefs.getBoolean(key, default)) }
    SwitchRow(title, detail, checked) { checked = it; vm.edit { putBoolean(key, it) } }
}

@SuppressLint("MissingPermission")
@Composable
fun SettingsScreen(state: UiState, vm: MainViewModel) {
    val context = LocalContext.current
    var bikes by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var incoming by remember { mutableStateOf<Map<String, Any>?>(null) }
    // al importar datos los campos vuelven a leer lo guardado
    var generation by remember { mutableStateOf(0) }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        uri?.let { vm.export { context.contentResolver.openOutputStream(it, "wt")!! } }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { vm.readBackup({ context.contentResolver.openInputStream(it)!! }) { values -> incoming = values } }
    }

    fun pickBike() {
        if (Build.VERSION.SDK_INT >= 31 && !context.granted(android.Manifest.permission.BLUETOOTH_CONNECT)) return ask.launch(permissions())
        val bonded = context.getSystemService(BluetoothManager::class.java).adapter?.bondedDevices?.toList().orEmpty()
        if (bonded.isEmpty()) context.open(vm, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) else bikes = bonded
    }

    androidx.compose.runtime.key(generation) {
        val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
        Section("En el tablero")
        Card {
            Field(vm, "Tu nombre", "rider", words)
            Field(vm, "Apodo de la moto", "vehicle", words)
            Note("Se envían al conectar.")
        }

        Section("Avisos")
        Card {
            Toggle(vm, "Llamadas", "Muestra quién llama", "calls", true)
            Toggle(vm, "Mensajes", "WhatsApp, SMS, Telegram y otros", "messages", true)
            Toggle(vm, "Navegación", "Indicaciones de Google Maps", "navigation", true)
        }

        Section("Respuesta automática")
        Card {
            Toggle(vm, "Responder mientras manejo", "Una vez cada 10 minutos por contacto", "autoReply", false)
            Field(vm, "Texto", "replyText", KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), "Voy manejando, te respondo luego.")
        }

        Section("Mantenimiento")
        Card { Field(vm, "Próximo cambio de aceite (km)", "oilKm", KeyboardOptions(keyboardType = KeyboardType.Number)) }

        Section("Conexión")
        Card(padding = 0) {
            NavRow("Elegir moto", state.stored.address ?: "Automática: la llamada TVS") { pickBike() }
            NavRow("Ajustes del teléfono para esta app", "Activa aquí el inicio automático", divider = true) {
                context.open(vm, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }
        }

        Section("Mis datos")
        Card(padding = 0) {
            NavRow("Exportar datos", "Guarda ajustes, viajes y cargas en un archivo") {
                export.launch("tablero-plus-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json")
            }
            NavRow("Importar datos", "Reemplaza los datos actuales por los del archivo", divider = true) { import.launch(arrayOf("*/*")) }
        }

        Section("Experimental")
        Card {
            Toggle(vm, "Texto del mensaje", "Después del nombre", "preview", false)
            Toggle(vm, "Canción que suena", "Al cambiar de tema", "music", false)
        }

        Section("Probar flechas (200 m)")
        ArrowGrid(state, vm)
    }

    if (bikes.isNotEmpty()) {
        val found = bikes
        ChoiceDialog("Elige tu moto", found.map { "${it.name}\n${it.address}" }, { bikes = emptyList() }) { vm.chooseBike(found[it].address) }
    }
    incoming?.let { values ->
        AlertDialog(
            onDismissRequest = { incoming = null },
            title = { Text("¿Reemplazar los datos actuales?") },
            text = { Text("Se cargarán los ajustes, viajes y cargas del archivo.") },
            confirmButton = {
                TextButton({ incoming = null; vm.restore(values).invokeOnCompletion { generation++ } }) { Text("Reemplazar") }
            },
            dismissButton = { TextButton({ incoming = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun ArrowGrid(state: UiState, vm: MainViewModel) {
    Maps.arrows.entries.toList().withIndex().chunked(4).forEach { group ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            group.forEach { (index, entry) ->
                Surface(Modifier.weight(1f), RoundedCornerShape(12.dp), com.yoezequiel.moto.ui.Surface, border = BorderStroke(1.dp, Line)) {
                    Column(
                        Modifier.clickable {
                            if (state.connected) vm.send(*Protocol.navigation(entry.value, 200, entry.key).toTypedArray())
                            else vm.notify("La moto no está conectada")
                        }.padding(4.dp, 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(ARROW_SYMBOLS[index], color = TextColor, fontSize = 24.sp)
                        Text(entry.key, color = Muted, fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
                    }
                }
            }
        }
    }
}

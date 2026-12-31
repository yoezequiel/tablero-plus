package com.yoezequiel.moto.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoezequiel.moto.MotoNotifications

fun permissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    add(Manifest.permission.READ_PHONE_STATE)
    add(Manifest.permission.ANSWER_PHONE_CALLS)
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

fun Context.granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

fun Context.open(vm: MainViewModel, intent: Intent) {
    runCatching { startActivity(intent) }.onFailure { vm.notify("No se pudo abrir") }
}

fun Context.openParking(vm: MainViewModel, place: String?) {
    if (place == null) vm.notify("Todavía no hay una ubicación guardada")
    else open(vm, Intent(Intent.ACTION_VIEW, Uri.parse("geo:$place?q=$place(Mi moto)")))
}

private fun Context.openMaps(vm: MainViewModel) = open(
    vm, packageManager.getLaunchIntentForPackage("com.google.android.apps.maps") ?: Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")),
)

private class Step(val name: String, val why: String, val action: () -> Unit)

/** Lo que falta configurar. Desaparece cuando todo está listo. */
@SuppressLint("BatteryLife")
private fun Context.pendingSteps(vm: MainViewModel, ask: () -> Unit): List<Step> = buildList {
    val own = Uri.parse("package:$packageName")
    if (permissions().any { !granted(it) }) add(Step("Dar permisos", "Bluetooth, ubicación y llamadas", ask))
    val listener = ComponentName(this@pendingSteps, MotoNotifications::class.java).flattenToString()
    if (!Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty().contains(listener)) {
        add(Step("Acceso a notificaciones", "Necesario para WhatsApp, llamadas y Maps") {
            open(vm, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
    }
    if (!getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) {
        add(Step("Quitar ahorro de batería", "Evita que el teléfono corte la conexión") {
            open(vm, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, own))
        })
    }
    if (!Settings.canDrawOverlays(this@pendingSteps)) {
        add(Step("Mostrar sobre otras apps", "Para contestar WhatsApp con el botón I") {
            open(vm, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, own))
        })
    }
}

@Composable
fun HomeScreen(state: UiState, vm: MainViewModel, onWrite: () -> Unit) {
    val context = LocalContext.current
    // Los permisos se conceden fuera de la app: se vuelven a revisar cada vez que se regresa
    var checks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        checks++
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { checks++ }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val dot = if (state.connected) Ok else if (state.running) Warn else Muted
            Box(Modifier.size(10.dp).background(dot, CircleShape))
            Spacer(Modifier.width(10.dp))
            val title = if (state.connected) "Moto conectada" else if (state.running) "Buscando la moto" else "Desconectada"
            Text(title, color = TextColor, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        }
        val mode = if (state.telemetry.rideMode != null) " · ${state.rideMode}" else ""
        Note(
            if (state.connected) "Avisos y navegación activos$mode" else if (state.running) state.status else "Los avisos no llegarán al tablero",
            Modifier.padding(top = 4.dp),
        )
        if (state.running) {
            OutlinedButton(vm::disconnect, Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Desconectar") }
        } else {
            PrimaryButton("Conectar") {
                if (permissions().all { context.granted(it) }) vm.connect() else ask.launch(permissions())
            }
        }
    }

    val steps = key(checks) { context.pendingSteps(vm) { ask.launch(permissions()) } }
    if (steps.isNotEmpty()) {
        Section("Falta configurar (${steps.size})")
        Card(padding = 0) {
            steps.forEachIndexed { i, step -> NavRow(step.name, step.why, Warn, i > 0, step.action) }
        }
    }

    FuelCard(state, vm)
    val odometer = state.odometer
    val oil = state.stored.oilKm
    Tiles(
        "Odómetro" to km(odometer),
        "Próximo aceite" to if (oil == null || odometer == null) "Sin definir" else "${(oil - odometer).toInt()} km",
    )

    Section("Accesos")
    Card(padding = 0) {
        val parking = state.stored.parking
        NavRow("Dónde dejé la moto", if (parking == null) "Se guarda al desconectarse" else "Guardado ${date(state.stored.parkingTime)}") {
            context.openParking(vm, parking)
        }
        NavRow("Navegar con Google Maps", "Las indicaciones aparecen en el tablero", divider = true) { context.openMaps(vm) }
        NavRow("Escribir en el tablero", "Manda un texto a la moto", divider = true, onClick = onWrite)
    }
}

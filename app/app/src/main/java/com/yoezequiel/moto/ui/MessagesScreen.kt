package com.yoezequiel.moto.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoezequiel.moto.Bike
import com.yoezequiel.moto.Protocol

private const val MAX_LENGTH = 18
private val PHRASES = listOf("Tu ex", "La policia", "Tu mama", "Baja la panza", "Se cayo una rueda", "NASA llamando", "Paga la moto", "Muy lento")

@Composable
fun MessagesScreen(state: UiState, vm: MainViewModel) {
    var draft by rememberSaveable { mutableStateOf("") }
    var sendAs by rememberSaveable { mutableIntStateOf(0) }

    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), Color.Black, border = BorderStroke(1.dp, Line)) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Vista previa", color = Muted, fontSize = 11.sp)
            Text(draft.ifBlank { "· · ·" }, Modifier.padding(vertical = 14.dp), TextColor, 22.sp, fontFamily = FontFamily.Monospace)
        }
    }
    OutlinedTextField(
        draft, { draft = it.take(MAX_LENGTH) }, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("Escribe tu mensaje") },
        supportingText = { Text("${draft.length}/$MAX_LENGTH · sin tildes ni emojis", Modifier.fillMaxWidth(), textAlign = TextAlign.End) },
    )

    Section("Mostrar como")
    Segmented(listOf("Llamada", "Mensaje", "Aviso"), sendAs) { sendAs = it }
    Note("“Aviso” todavía no está probado en tu tablero.")

    PrimaryButton("Enviar a la moto", enabled = state.connected) {
        val build: (String) -> ByteArray = when (sendAs) { 0 -> Protocol::caller; 1 -> Protocol::sms; else -> Protocol::alert }
        if (draft.isBlank()) vm.toast("Escribe algo primero") else { Bike.popup(build(draft)); vm.toast("Enviado") }
    }

    Section("Frases rápidas")
    PHRASES.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            pair.forEach { phrase -> OutlinedButton({ draft = phrase }, Modifier.weight(1f)) { Text(phrase, color = TextColor) } }
        }
    }
}

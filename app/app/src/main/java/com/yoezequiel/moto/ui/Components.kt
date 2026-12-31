package com.yoezequiel.moto.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CardShape = RoundedCornerShape(12.dp)

@Composable
fun Section(title: String) =
    Text(title, Modifier.padding(start = 2.dp, top = 16.dp, bottom = 4.dp), Muted, 13.sp, fontWeight = FontWeight.Medium)

@Composable
fun Note(text: String, modifier: Modifier = Modifier) = Text(text, modifier.fillMaxWidth(), Muted, 13.sp)

@Composable
fun Card(modifier: Modifier = Modifier, padding: Int = 16, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), CardShape, com.yoezequiel.moto.ui.Surface) {
        Column((if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(padding.dp), content = content)
    }
}

/** Etiqueta a la izquierda, valor a la derecha. */
@Composable
fun LabelValue(label: String, value: String) = Row(Modifier.fillMaxWidth()) {
    Text(label, Modifier.weight(1f), Muted, 14.sp)
    Text(value, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun Tiles(left: Pair<String, String>, right: Pair<String, String>) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        listOf(left, right).forEach { (label, value) ->
            Card(Modifier.weight(1f).fillMaxHeight(), 14) {
                Text(label, color = Muted, fontSize = 12.sp)
                Text(value, Modifier.padding(top = 4.dp), TextColor, 21.sp, fontWeight = FontWeight.Medium)
            }
        }
    }

@Composable
fun NavRow(title: String, detail: String, mark: Color? = null, divider: Boolean = false, onClick: () -> Unit) {
    if (divider) HorizontalDivider(Modifier.padding(start = 16.dp), color = Line)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (mark != null) {
            Box(Modifier.size(8.dp).background(mark, CircleShape))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = Muted, fontSize = 12.sp)
        }
        Text("›", color = Muted, fontSize = 22.sp)
    }
}

@Composable
fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = Muted, fontSize = 12.sp)
        }
        Switch(checked, onChange)
    }

@Composable
fun PrimaryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().padding(top = 12.dp).height(50.dp), enabled, CardShape) { Text(label, fontSize = 15.sp) }

@Composable
fun LinkButton(label: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.fillMaxWidth()) { Text(label, color = Accent, textAlign = TextAlign.Center) }

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) =
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, name ->
            SegmentedButton(i == selected, { onSelect(i) }, SegmentedButtonDefaults.itemShape(i, options.size)) { Text(name) }
        }
    }

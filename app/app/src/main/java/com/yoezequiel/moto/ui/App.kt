package com.yoezequiel.moto.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yoezequiel.moto.R

private enum class Tab(val label: String, val title: String, val icon: Int) {
    HOME("Inicio", "Apache RTR 200 4V", R.drawable.ic_home),
    DASHBOARD("Tablero", "Tablero", R.drawable.ic_gauge),
    MESSAGES("Mensajes", "Mensajes", R.drawable.ic_message),
    RECORDS("Registro", "Registro", R.drawable.ic_flag),
    SETTINGS("Ajustes", "Ajustes", R.drawable.ic_settings),
}

@Composable
fun App(initialTab: Int, vm: MainViewModel = viewModel(factory = MainViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, Tab.entries.lastIndex)) }
    val tab = Tab.entries[selected]
    val context = LocalContext.current
    LaunchedEffect(vm) {
        vm.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = it == tab,
                        onClick = { selected = it.ordinal },
                        icon = { Icon(painterResource(it.icon), contentDescription = null) },
                        label = { Text(it.label) },
                    )
                }
            }
        },
    ) { insets ->
        key(tab) {
            Column(
                Modifier.fillMaxSize().padding(insets).imePadding().verticalScroll(rememberScrollState()).padding(16.dp, 8.dp, 16.dp, 24.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Text(tab.title, Modifier.padding(vertical = 8.dp), TextColor, 24.sp, fontWeight = FontWeight.Medium)
                when (tab) {
                    Tab.HOME -> HomeScreen(state, vm) { selected = Tab.MESSAGES.ordinal }
                    Tab.DASHBOARD -> DashboardScreen(state, vm)
                    Tab.MESSAGES -> MessagesScreen(state, vm)
                    Tab.RECORDS -> RecordsScreen(state, vm)
                    Tab.SETTINGS -> SettingsScreen(state, vm)
                }
            }
        }
    }
}

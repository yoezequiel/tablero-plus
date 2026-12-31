package com.yoezequiel.moto

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yoezequiel.moto.ui.App
import com.yoezequiel.moto.ui.TableroTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val initialTab = intent.getIntExtra("tab", 0)
        setContent { TableroTheme { App(initialTab) } }
        if (Bike.prefs(this).getBoolean("enabled", false)) BikeService.start(this)
    }
}

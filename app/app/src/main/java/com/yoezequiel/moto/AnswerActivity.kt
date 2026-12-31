package com.yoezequiel.moto

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Pantalla invisible para contestar llamadas de otras apps (WhatsApp).
 * Android solo deja abrir su pantalla de llamada a quien tiene algo visible: con
 * "Mostrar sobre otras apps" podemos abrir esta, y desde ella contestar.
 */
class AnswerActivity : Activity() {
    private var sent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        // Con el teléfono bloqueado puede no llegar el foco
        Handler(Looper.getMainLooper()).postDelayed(::answer, 700)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) answer()
    }

    @Suppress("DEPRECATION")
    private fun answer() {
        if (sent) return
        sent = true
        val action: PendingIntent? = intent.getParcelableExtra(EXTRA_ACTION)
        val options = if (Build.VERSION.SDK_INT >= 34) {
            ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                .toBundle()
        } else null
        runCatching { action?.send(this, 0, null, null, null, null, options) }
            .onFailure { Log.i("MiMoto", "no se pudo contestar: $it") }
        finish()
    }

    companion object {
        private const val EXTRA_ACTION = "action"

        fun start(context: Context, action: PendingIntent) {
            context.startActivity(
                Intent(context, AnswerActivity::class.java)
                    .putExtra(EXTRA_ACTION, action)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            )
        }
    }
}

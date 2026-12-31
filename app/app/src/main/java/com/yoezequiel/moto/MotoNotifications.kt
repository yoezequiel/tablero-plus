package com.yoezequiel.moto

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.util.Log

/** Lee las notificaciones del teléfono y las lleva al tablero. No guarda ni envía nada fuera. */
class MotoNotifications : NotificationListenerService() {
    private var call: StatusBarNotification? = null
    private var ringingKey: String? = null
    private var caller = ""
    private var ringStart = 0L
    private var held: ByteArray? = null
    private var lastPress = 0L
    private var rejectPending = false
    private val recent = HashMap<String, Long>()
    private var route: List<ByteArray> = emptyList()
    private var routeKey: String? = null
    private var pauseRouteUntil = 0L
    private var lastLog = ""
    private var lastTrack = ""
    private val missed = HashSet<String>()

    override fun onListenerConnected() {
        instance = this
        BikeService.revive(this)
        Bike.main.removeCallbacks(music)
        Bike.main.post(music)
        Bike.main.removeCallbacks(keepRoute)
        Bike.main.post(keepRoute)
        // si ya había una ruta en marcha, retomarla
        runCatching { activeNotifications?.filter { it.packageName == MAPS }?.forEach { onNotificationPosted(it) } }
    }

    override fun onListenerDisconnected() {
        instance = null
        Bike.main.removeCallbacks(music)
        Bike.main.removeCallbacks(keepRoute)
        requestRebind(ComponentName(this, MotoNotifications::class.java))
    }

    private fun on(key: String, default: Boolean) = Bike.prefs(this).getBoolean(key, default)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        when {
            sbn.packageName == MAPS -> if (on("navigation", true)) navigation(sbn, title, text)
            n.category == Notification.CATEGORY_MISSED_CALL -> { missed.add(sbn.key); Bike.missedCalls = missed.size }
            n.category == Notification.CATEGORY_CALL -> if (on("calls", true)) incomingCall(sbn, title)
            n.category == Notification.CATEGORY_MESSAGE || sbn.packageName in MESSENGERS ->
                if (on("messages", true)) message(sbn, title, text)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key == call?.key) call = null
        if (sbn.key == ringingKey) stopRinging()
        if (sbn.packageName == MAPS && sbn.key == routeKey) { route = emptyList(); routeKey = null }
        if (missed.remove(sbn.key)) Bike.missedCalls = missed.size
    }

    private fun navigation(sbn: StatusBarNotification, title: String, text: String) {
        val n = sbn.notification
        if (n.flags and Notification.FLAG_ONGOING_EVENT == 0 || title.isBlank()) return
        val sub = n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        // Solo la notificación de Maps, para ajustar la lectura
        val seen = "title=$title | text=$text | sub=$sub"
        if (seen != lastLog) { lastLog = seen; Log.i("MiMoto", "maps: $seen") }
        val (arrow, meters, label) = Maps.parse(title, text)
        val remaining = Maps.remaining(sub)
        val footer = remaining?.let { "Falta $it" }.orEmpty()
        val first = route.isEmpty()
        route = Protocol.navigation(arrow, meters, label, footer)
        routeKey = sbn.key
        if (first || System.currentTimeMillis() > pauseRouteUntil) Bike.send(*route.toTypedArray())
    }

    // El tablero borra la flecha solo: hay que repetirla mientras dure la ruta
    private val keepRoute = object : Runnable {
        override fun run() {
            if (route.isNotEmpty() && Bike.connected && System.currentTimeMillis() > pauseRouteUntil) Bike.send(*route.toTypedArray())
            Bike.main.postDelayed(this, 1500)
        }
    }

    /** Deja ver una llamada o mensaje antes de volver a la flecha. */
    private fun pauseRoute() { pauseRouteUntil = maxOf(pauseRouteUntil, System.currentTimeMillis() + 7000) }

    private fun incomingCall(sbn: StatusBarNotification, name: String) {
        call = sbn
        if (!isRinging(sbn.notification)) {
            // Ya contestada: vuelve la navegación
            if (ringingKey == sbn.key) stopRinging()
            return
        }
        // El marcador reutiliza la misma clave en cada llamada: se compara con la que está sonando
        if (ringingKey == sbn.key) return
        ringingKey = sbn.key
        caller = name.ifBlank { "Llamada" }
        ringStart = System.currentTimeMillis()
        Log.i("MiMoto", "llamada entrante, acciones: " + sbn.notification.actions?.map { it.title })
        Bike.main.removeCallbacks(ring)
        Bike.main.post(ring)
    }

    private fun isRinging(n: Notification) =
        n.actions?.any { matches(it.title, ANSWER) } == true ||
            (n.actions.isNullOrEmpty() && n.fullScreenIntent != null)

    // Mientras suena se repite el nombre y la flecha no lo tapa
    private val ring = object : Runnable {
        override fun run() {
            if (ringingKey == null) return
            if (System.currentTimeMillis() - ringStart > 60_000) return stopRinging()
            pauseRoute()
            Bike.send(Protocol.caller(caller))
            Bike.main.postDelayed(this, 400) // mismo ritmo que la app oficial
        }
    }

    private fun stopRinging() {
        cancelReject()
        ringingKey = null
        Bike.main.removeCallbacks(ring)
        pauseRouteUntil = 0
        val waiting = held
        held = null
        if (waiting != null) popup(waiting)
        else if (route.isNotEmpty()) Bike.send(*route.toTypedArray())
    }

    /** Aviso temporal: tapa la navegación unos segundos, pero nunca una llamada. */
    fun popup(packet: ByteArray) {
        if (ringingKey != null) { held = packet; return }
        pauseRoute()
        Bike.send(packet)
    }

    private fun message(sbn: StatusBarNotification, title: String, text: String) {
        val n = sbn.notification
        if (n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0 || title.isBlank()) return
        val now = System.currentTimeMillis()
        val id = "${sbn.packageName}|$title|$text"
        if (now - (recent[id] ?: 0) < 15000) return
        if (recent.size > 100) recent.clear()
        recent[id] = now
        popup(Protocol.sms(title))
        if (on("preview", false) && text.isNotBlank()) Bike.main.postDelayed({ popup(Protocol.alert(text)) }, 4000)
        if (on("autoReply", false) && (Bike.telemetry.speed ?: 0) > 0) reply(sbn, title)
    }

    /** Responde una vez cada 10 minutos por contacto, solo con la moto en movimiento. */
    private fun reply(sbn: StatusBarNotification, contact: String) {
        val id = "reply|${sbn.packageName}|$contact"
        val now = System.currentTimeMillis()
        if (now - (recent[id] ?: 0) < 600_000) return
        val action = sbn.notification.actions?.firstOrNull { !it.remoteInputs.isNullOrEmpty() } ?: return
        val inputs = action.remoteInputs
        val answer = Bike.prefs(this).getString("replyText", "")!!.ifBlank { "Voy manejando, te respondo luego." }
        val results = Bundle()
        inputs.forEach { results.putCharSequence(it.resultKey, answer) }
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, results)
        runCatching { action.actionIntent.send(this, 0, intent) }.onSuccess { recent[id] = now }
    }

    /**
     * Pulsación corta de I. La moto manda la misma señal siempre, así que se cuentan:
     * con la llamada sonando, una corta y dos seguidas contestan.
     */
    fun cutButton() {
        val now = SystemClock.elapsedRealtime()
        val bounce = now - lastPress < 150
        lastPress = now
        if (bounce) return
        if (ringingKey == null) { rejectCall(); return }
        if (rejectPending) {
            Log.i("MiMoto", "botón I: dos pulsaciones, contestar")
            cancelReject()
            answerCall()
        } else {
            Log.i("MiMoto", "botón I: una pulsación, espero la segunda")
            rejectPending = true
            Bike.main.postDelayed(delayedReject, DOUBLE_PRESS_MS)
        }
    }

    private val delayedReject = Runnable {
        rejectPending = false
        Log.i("MiMoto", "botón I: cortar")
        rejectCall()
    }

    private fun cancelReject() {
        rejectPending = false
        Bike.main.removeCallbacks(delayedReject)
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun answerCall() {
        val current = call ?: return
        val action = current.notification.actions?.firstOrNull { matches(it.title, ANSWER) }
        val allowed = checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        val telecom = getSystemService(TelecomManager::class.java)
        // Las llamadas del teléfono se contestan por el sistema; las de WhatsApp, con su botón
        if (allowed && current.packageName == telecom.defaultDialerPackage) telecom.acceptRingingCall()
        else if (action != null) runCatching { open(action.actionIntent) }
            .onFailure { Log.i("MiMoto", "no se pudo contestar: $it") }
        else if (allowed) telecom.acceptRingingCall()
    }

    // Contestar abre una pantalla: Android 14 exige pedirlo de forma explícita
    private fun open(intent: PendingIntent) {
        val options = if (Build.VERSION.SDK_INT >= 34) {
            ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                .toBundle()
        } else null
        intent.send(this, 0, null, null, null, null, options)
    }

    /** Botón I: contesta si está sonando, corta si ya está en curso. false = no hay llamada. */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun callButton(): Boolean {
        val current = call ?: return false
        val answer = current.notification.actions?.firstOrNull { matches(it.title, ANSWER) }
        if (answer == null && current.notification.fullScreenIntent == null) {
            rejectCall()
        } else if (answer != null) {
            runCatching { open(answer.actionIntent) }
        } else if (checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
            getSystemService(TelecomManager::class.java).acceptRingingCall()
        }
        return true
    }

    /** Botón de la moto para cortar la llamada. */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun rejectCall() {
        val action = call?.notification?.actions?.firstOrNull { matches(it.title, REJECT) }
        if (action != null) {
            runCatching { action.actionIntent.send() }
            call = null
        } else if (call != null && checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
            getSystemService(TelecomManager::class.java).endCall()
            call = null
        }
    }

    private fun matches(title: CharSequence?, words: List<String>) =
        title != null && words.any { title.toString().lowercase().contains(it) }

    // Título de la canción al cambiar de tema
    private val music = object : Runnable {
        override fun run() {
            if (on("music", false) && Bike.connected) runCatching {
                val sessions = getSystemService(MediaSessionManager::class.java)
                    .getActiveSessions(ComponentName(this@MotoNotifications, MotoNotifications::class.java))
                val track = sessions.firstOrNull { it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING }
                    ?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                if (track != null && track != lastTrack) {
                    lastTrack = track
                    popup(Protocol.alert(track))
                }
            }
            Bike.main.postDelayed(this, 3000)
        }
    }

    companion object {
        var instance: MotoNotifications? = null
        private const val MAPS = "com.google.android.apps.maps"
        private const val DOUBLE_PRESS_MS = 2000L
        private val MESSENGERS = setOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.instagram.android",
            "com.facebook.orca", "com.google.android.apps.messaging", "com.android.mms", "com.transsion.message",
        )
        private val ANSWER = listOf("responder", "contestar", "answer", "aceptar", "atender")
        private val REJECT = listOf("rechazar", "decline", "reject", "colgar", "hang", "ignorar", "finalizar")
    }
}

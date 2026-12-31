package com.yoezequiel.moto

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.*
import android.util.Log
import android.telephony.TelephonyManager
import java.util.UUID
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
class BikeService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var writer: BluetoothGattCharacteristic? = null
    private val queue = ArrayDeque<ByteArray>()
    private var writing = false
    private var ready = false
    private var lastData = 0L
    private var lastAttempt = 0L
    private var seconds = 0
    private val lastPackets = HashMap<Byte, String>()
    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var trips: Trips
    private val scope = MainScope()
    private val store by lazy { bikeStore }
    private val live get() = store.live.value

    private val adapter get() = getSystemService(BluetoothManager::class.java).adapter

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        store.update { copy(running = true) }
        trips = Trips(prefs)
        scope.launch(start = CoroutineStart.UNDISPATCHED) { store.commands.collect { enqueue(*it.toTypedArray()) } }
        // Con el lector de notificaciones activo, los avisos pasan por él
        scope.launch(start = CoroutineStart.UNDISPATCHED) { store.popups.collect { if (!live.listening) enqueue(it) } }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Conexión con la moto", NotificationManager.IMPORTANCE_LOW)
        )
        registerReceiver(bluetoothState, IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        })
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!hasPermission(Manifest.permission.BLUETOOTH_CONNECT) && Build.VERSION.SDK_INT >= 31) {
            stopSelf()
            return START_NOT_STICKY
        }
        foreground()
        if (intent?.action == ACTION_STOP) {
            prefs.edit().putBoolean("enabled", false).apply()
            enqueue(Protocol.disconnectCommand)
            handler.postDelayed({ stopSelf() }, 600)
            return START_NOT_STICKY
        }
        prefs.edit().putBoolean("enabled", true).apply()
        scheduleRevive()
        if (gatt == null) connect(false)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(bluetoothState)
        lost("Desconectada")
        close()
        scope.cancel()
        store.update { copy(running = false) }
        super.onDestroy()
    }

    private fun hasPermission(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_bike)
            .setContentTitle("Tablero+")
            .setContentText(live.status)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun foreground() {
        if (Build.VERSION.SDK_INT < 29) return startForeground(1, notification())
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        if (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        // Android no permite el tipo "location" al arrancar desde segundo plano
        runCatching { startForeground(1, notification(), type) }
            .onFailure { startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) }
    }

    private fun status(text: String) {
        store.update { copy(status = text) }
        getSystemService(NotificationManager::class.java).notify(1, notification())
    }

    // ---------- Conexión ----------

    private fun connect(auto: Boolean) {
        close()
        lastAttempt = SystemClock.elapsedRealtime()
        if (adapter?.isEnabled != true) return status("Bluetooth apagado")
        val address = prefs.getString("address", null)
            ?: adapter.bondedDevices.firstOrNull { it.name == "TVS" }?.address
            ?: return status("Empareja la moto y elígela en Inicio")
        status("Buscando la moto…")
        gatt = adapter.getRemoteDevice(address).connectGatt(this, auto, callback, BluetoothDevice.TRANSPORT_LE)
    }

    private fun close() {
        gatt?.let { it.disconnect(); it.close() }
        gatt = null
        writer = null
        ready = false
        writing = false
        queue.clear()
    }

    private fun lost(text: String) {
        if (live.connected) {
            trips.finish(live.telemetry)
            store.update { copy(connected = false, telemetry = telemetry.copy(speed = null, rpm = null, gear = null)) }
            saveParking()
        }
        if (wakeLock?.isHeld == true) wakeLock?.release()
        status(text)
    }

    private fun reconnect(delay: Long = 1500) {
        lost("Reconectando…")
        close()
        handler.removeCallbacks(retry)
        handler.postDelayed(retry, delay)
    }

    // autoConnect = true: Android se conecta solo apenas la moto vuelve a aparecer
    private val retry = Runnable { if (gatt == null) connect(true) }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, code: Int, state: Int) {
            handler.post {
                if (g != gatt) return@post
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    status("Conectando…")
                    lastAttempt = SystemClock.elapsedRealtime()
                    handler.postDelayed({ if (g == gatt) g.discoverServices() }, 600)
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) reconnect()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, code: Int) {
            handler.post {
                if (g != gatt) return@post
                val service = g.getService(uuid("5500"))
                val notify = service?.getCharacteristic(uuid("5501"))
                writer = service?.getCharacteristic(uuid("5502"))
                if (notify == null || writer == null) return@post reconnect(5000)
                if (g.device.bondState == BluetoothDevice.BOND_NONE) {
                    status("Escribe el código que muestra la moto")
                    g.device.createBond()
                }
                g.setCharacteristicNotification(notify, true)
                val cccd = notify.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                g.writeDescriptor(cccd)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, code: Int) {
            // Si falla por falta de emparejamiento, se reintenta al terminar de emparejar
            handler.post { if (g == gatt && code == BluetoothGatt.GATT_SUCCESS) greet() }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, code: Int) {
            handler.post { writing = false; pump() }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            val data = c.value.copyOf()
            handler.post { if (g == gatt) received(data) }
        }
    }

    private fun greet() {
        ready = true
        lastData = SystemClock.elapsedRealtime()
        enqueue(Protocol.model())
        handler.postDelayed({
            if (!ready) return@postDelayed
            val status = phoneStatus()
            enqueue(Protocol.vehicleName(prefs.getString("vehicle", "")!!), status, status, status, Protocol.connectCommand)
            enqueue(clock(), Protocol.riderName(prefs.getString("rider", "")!!), Protocol.keepAlive)
        }, 1300)
    }

    private fun received(data: ByteArray) {
        lastData = SystemClock.elapsedRealtime()
        if (!live.connected) {
            store.update { copy(connected = true) }
            status("Conectada")
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "moto:conexion").apply { acquire(12 * 3600_000L) }
        }
        // Registro para descubrir qué manda cada botón: solo cuando cambia algo
        val hex = data.joinToString("") { "%02x".format(it) }
        if (data.isNotEmpty()) {
            val changed = lastPackets.put(data[0], hex) != hex
            // Lo que no es telemetría continua se anota siempre, aunque se repita (botones)
            if (changed || data[0].toInt().toChar() !in "AREVW") Log.i("MiMoto", "moto: $hex")
        }
        val t = live.telemetry.apply(data)
        val range = FuelStore.update(prefs, t) { store.popup(Protocol.sms("Cargar nafta")) }
        store.update { copy(telemetry = t, estimatedRange = range?.takeIf { t.distanceToEmpty == null } ?: estimatedRange) }
        trips.update(t)
        Storage.remember(prefs, t)
        if (t.locationTag == 1) infoButton()
        if (t.cutCall == 1) store.press(CallButton.SHORT)
    }

    private var lastButton = 0L

    /** La moto repite la señal B: se confirma y se actúa una sola vez. */
    private fun infoButton() {
        enqueue(Protocol.locationAck)
        val now = SystemClock.elapsedRealtime()
        if (now - lastButton < 12000) return
        lastButton = now
        if (live.callActive) return store.press(CallButton.LONG)
        saveParking()
        store.popup(Protocol.sms("Lugar guardado"))
    }

    // ---------- Envío ----------

    fun enqueue(vararg packets: ByteArray) {
        if (!ready) return
        packets.forEach { if (queue.size < 60) queue.addLast(it) }
        pump()
    }

    private fun pump() {
        val g = gatt ?: return
        val c = writer ?: return
        if (writing || queue.isEmpty()) return
        c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        c.value = queue.removeFirst()
        writing = g.writeCharacteristic(c)
        // Si Android no responde, no dejar la cola trabada
        handler.removeCallbacks(unstick)
        handler.postDelayed(unstick, 1000)
    }

    private val unstick = Runnable { writing = false; pump() }

    private fun clock(): ByteArray {
        val now = java.util.Calendar.getInstance()
        return Protocol.clock(now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE))
    }

    private fun phoneStatus(): ByteArray {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val percent = battery?.let { it.getIntExtra("level", 0) * 100 / it.getIntExtra("scale", 100) } ?: 0
        val phone = getSystemService(TelephonyManager::class.java)
        val signal = if (Build.VERSION.SDK_INT >= 28) phone.signalStrength?.level ?: 0 else 4
        val network = runCatching {
            when (phone.dataNetworkType) {
                0 -> 0
                1, 2, 4, 7, 11, 16 -> 1
                13, 19, 20 -> 3
                else -> 2
            }
        }.getOrDefault(3)
        return Protocol.status(signal, percent, live.missedCalls, network)
    }

    // ---------- Vigilancia ----------

    private val tick = object : Runnable {
        override fun run() {
            seconds++
            if (seconds % 300 == 0) scheduleRevive()
            val now = SystemClock.elapsedRealtime()
            if (ready && live.connected) {
                if (seconds % 2 == 0) enqueue(Protocol.keepAlive)
                if (seconds % 10 == 0) enqueue(phoneStatus())
                if (seconds % 60 == 0) enqueue(clock())
                // La moto habla varias veces por segundo: el silencio significa enlace colgado
                if (now - lastData > 8000) reconnect()
            } else if (ready && now - lastData > 12000) {
                reconnect()
            } else if (!ready && now - lastAttempt > 45000) {
                connect(true)
            }
            handler.postDelayed(this, 1000)
        }
    }

    private val bluetoothState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)) {
                    BluetoothAdapter.STATE_ON -> connect(false)
                    BluetoothAdapter.STATE_OFF -> { lost("Bluetooth apagado"); close() }
                }
            } else if (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0) == BluetoothDevice.BOND_BONDED) {
                connect(false)
            }
        }
    }

    /** Si el sistema mata la app, esta alarma la vuelve a levantar. */
    private fun scheduleRevive() {
        val alarm = PendingIntent.getBroadcast(this, 0, Intent(this, Revive::class.java), PendingIntent.FLAG_IMMUTABLE)
        getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 10 * 60_000L, alarm
        )
    }

    private fun saveParking() {
        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) return
        val manager = getSystemService(LocationManager::class.java)
        fun save(l: Location?) {
            if (l != null) prefs.edit()
                .putString("parking", "${l.latitude},${l.longitude}")
                .putLong("parkingTime", System.currentTimeMillis()).apply()
        }
        runCatching {
            save(manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time })
            if (Build.VERSION.SDK_INT >= 30 && manager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                manager.getCurrentLocation(LocationManager.GPS_PROVIDER, null, mainExecutor, ::save)
        }
    }

    companion object {
        const val ACTION_STOP = "stop"
        private const val CHANNEL = "conexion"
        private fun uuid(short: String) = UUID.fromString("0000$short-d102-11e1-9b23-000240198212")

        fun start(context: Context) {
            runCatching { context.startForegroundService(Intent(context, BikeService::class.java)) }
        }

        /** Solo arranca si el usuario no la detuvo a propósito. */
        fun revive(context: Context) {
            if (context.prefs.getBoolean("enabled", false) && !context.bikeStore.live.value.running) start(context)
        }
    }
}

/** Arranque del teléfono, actualización de la app, moto a la vista y alarma periódica. */
class Revive : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = BikeService.revive(context)
}

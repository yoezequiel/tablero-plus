package com.yoezequiel.moto

/** Protocolo del tablero Apache RTR 200 4V. Ver docs/protocolo.md. */
object Protocol {
    private const val MAX_PACKET = 20

    private fun text(prefix: String, value: String, maxBytes: Int): ByteArray {
        // El tablero no dibuja tildes ni emojis: se pasan a ASCII
        val clean = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .filter { it.code in 32..126 && it != '$' }
            .trim()
        return (prefix + clean.take(maxBytes) + "$").toByteArray(Charsets.US_ASCII)
    }

    fun model() = "VRTR 200$".toByteArray()
    fun vehicleName(name: String) = text("V", name.ifBlank { "APACHE" }, 16)
    fun riderName(name: String) = text("M", name.ifBlank { "Piloto" }, 16)
    fun caller(name: String) = text("C", name, 18)
    fun sms(from: String) = text("I", from, 18)

    fun alert(message: String): ByteArray = byteArrayOf('J'.code.toByte(), 0) + text("", message, MAX_PACKET - 3)

    fun clock(hour24: Int, minute: Int): ByteArray {
        val hour12 = (hour24 % 12).let { if (it == 0) 12 else it }
        return byteArrayOf('H'.code.toByte(), hour12.toByte(), minute.toByte(), (if (hour24 >= 12) 1 else 0).toByte())
    }

    fun batteryBars(percent: Int) = when {
        percent < 10 -> 0
        percent < 20 -> 1
        percent < 40 -> 2
        percent < 60 -> 3
        percent < 80 -> 4
        else -> 5
    }

    /** network: 0 sin dato, 1 = 2G, 2 = 3G, 3 = 4G o superior */
    fun status(signal: Int, batteryPercent: Int, missedCalls: Int, network: Int) = byteArrayOf(
        'X'.code.toByte(), signal.toByte(), batteryBars(batteryPercent).toByte(),
        missedCalls.coerceIn(0, 99).toByte(), 0, network.toByte(),
    )

    val connectCommand = byteArrayOf('W'.code.toByte(), 0x11)
    val disconnectCommand = byteArrayOf('W'.code.toByte(), 0xFF.toByte())
    val keepAlive = "L[".toByteArray()
    /** Respuesta a la marca de ubicación (B): sin ella la moto la repite 10 veces. */
    val locationAck = byteArrayOf('W'.code.toByte(), 1)

    /** Dos paquetes: flecha + distancia + primera línea, y segunda línea si hace falta. */
    fun navigation(arrow: Int, meters: Int, instruction: String, footer: String = ""): List<ByteArray> {
        val km = meters > 1000
        // Décimas de la unidad mostrada: metros*10 o km*10
        val value = (if (km) meters / 100 else meters * 10).coerceIn(0, 0xFFFF)
        val full = String(text("", instruction, 30), Charsets.US_ASCII).dropLast(1)
        val first = full.take(12)
        // Si hay dato de lo que falta, ocupa la segunda línea
        val second = if (footer.isEmpty()) full.drop(12).take(18) else String(text("", footer, 18), Charsets.US_ASCII).dropLast(1)
        val head = byteArrayOf(
            'N'.code.toByte(), (value shr 8).toByte(), value.toByte(), (if (km) 1 else 0).toByte(),
            arrow.toByte(), (if (second.isEmpty()) 1 else 2).toByte(),
        ) + "$first$".toByteArray()
        return if (second.isEmpty()) listOf(head) else listOf(head, "O$second$".toByteArray())
    }
}

/** Todo lo que la moto informa. null = todavía no llegó. */
data class Telemetry(
    val speed: Int? = null,
    val rpm: Int? = null,
    val gear: Int? = null,
    val fuelBars: Int? = null,
    val odometerKm: Double? = null,
    val averageSpeed: Int? = null,
    val topSpeed: Int? = null,
    val bestSprintSeconds: Double? = null,
    val distanceToEmpty: Int? = null,
    val serviceValue: Int? = null,
    val serviceDue: Int? = null,
    val engineWarning: Int? = null,
    val info: Int? = null,
    val cutCall: Int? = null,
    val locationTag: Int? = null,
    val rideMode: Int? = null, // botón Mode: 1, 2 o 3
) {
    /** Aplica una notificación de 5501. Se detiene ante una letra desconocida. */
    fun apply(p: ByteArray): Telemetry {
        var t = copy(info = null, cutCall = null, locationTag = null)
        var i = 0
        while (i < p.size) {
            val tag = p[i].toInt().toChar()
            val size = SIZES[tag] ?: break
            if (i + size > p.size) break
            fun num(from: Int, count: Int) = (from until from + count).fold(0) { acc, k -> (acc shl 8) or (p[i + k].toInt() and 0xFF) }
            t = when (tag) {
                'A' -> t.copy(speed = num(1, 1).let { if (it == 255) 0 else it })
                'R' -> t.copy(rpm = num(1, 2))
                'P' -> t.copy(gear = num(1, 1))
                'F' -> t.copy(fuelBars = num(1, 1).takeIf { it != 255 })
                'O' -> t.copy(odometerKm = num(1, 3) / 10.0)
                'Z' -> t.copy(averageSpeed = num(1, 1))
                'I' -> t.copy(topSpeed = num(1, 1))
                'Q' -> t.copy(bestSprintSeconds = num(1, 1) / 10.0)
                'C' -> t.copy(distanceToEmpty = num(1, 2))
                'D' -> t.copy(serviceValue = num(1, 2))
                'S' -> t.copy(serviceDue = num(1, 1))
                'E' -> t.copy(engineWarning = num(1, 1))
                'W' -> t.copy(info = num(1, 1))
                'Y' -> t.copy(cutCall = num(1, 1))
                'B' -> t.copy(locationTag = num(1, 1))
                'V' -> t.copy(rideMode = num(1, 1))
                else -> t
            }
            i += size
        }
        return t
    }

    private companion object {
        val SIZES = mapOf(
            'A' to 3, 'R' to 3, 'P' to 2, 'F' to 2, 'O' to 5, 'Z' to 3, 'I' to 3, 'Q' to 3,
            'C' to 3, 'D' to 3, 'S' to 2, 'E' to 2, 'T' to 2, 'W' to 2, 'Y' to 2, 'L' to 2,
            'B' to 2, 'U' to 9, 'V' to 2,
        )
    }
}

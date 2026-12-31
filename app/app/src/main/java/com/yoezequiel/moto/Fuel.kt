package com.yoezequiel.moto

/** Aprende el rendimiento a partir de las barras de nafta y el odómetro. Sin dependencias de Android. */
data class FuelState(
    val level: Int? = null,          // barras ya confirmadas
    val candidate: Int? = null,      // lectura nueva esperando estabilizarse
    val candidateSince: Long = 0,
    val dropOdometer: Double? = null, // km en que bajó la última barra
    val fillOdometer: Double? = null, // km de la última carga detectada
    val samples: List<Double> = emptyList(), // km recorridos por cada barra
) {
    val kmPerBar: Double? get() = if (samples.isEmpty()) null else samples.average()

    fun range(odometer: Double): Int? {
        val perBar = kmPerBar ?: return null
        val bars = level ?: return null
        val used = dropOdometer?.let { (odometer - it).coerceIn(0.0, perBar) } ?: 0.0
        return (bars * perBar - used).coerceAtLeast(0.0).toInt()
    }

    /** La aguja se mueve en curvas y pendientes: un cambio vale solo si se mantiene. */
    fun update(bars: Int, odometer: Double, now: Long): FuelState {
        if (level == null) return copy(level = bars, candidate = null)
        if (bars == level) return copy(candidate = null)
        if (bars != candidate) return copy(candidate = bars, candidateSince = now)
        if (now - candidateSince < STABLE_MS) return this
        val next = copy(level = bars, candidate = null)
        if (bars > level) return next.copy(dropOdometer = null, fillOdometer = odometer)
        // Solo de una bajada a la siguiente se sabe cuánto duró una barra completa
        val km = dropOdometer?.let { (odometer - it) / (level - bars) }
        val learned = if (km != null && km in 3.0..150.0) (samples + km).takeLast(12) else samples
        return next.copy(dropOdometer = odometer, samples = learned)
    }

    companion object { const val STABLE_MS = 90_000L }
}

/** Carga anotada a mano. */
data class Refill(val time: Long, val odometer: Double, val liters: Double, val cost: Double, val full: Boolean)

/** km/l entre los dos últimos tanques llenos, sumando las cargas parciales intermedias. */
fun consumption(refills: List<Refill>): Double? {
    val ordered = refills.sortedBy { it.time }
    val last = ordered.indexOfLast { it.full }
    if (last <= 0) return null
    val previous = ordered.subList(0, last).indexOfLast { it.full }
    if (previous < 0) return null
    val liters = ordered.subList(previous + 1, last + 1).sumOf { it.liters }
    val km = ordered[last].odometer - ordered[previous].odometer
    return if (liters > 0 && km > 0) km / liters else null
}

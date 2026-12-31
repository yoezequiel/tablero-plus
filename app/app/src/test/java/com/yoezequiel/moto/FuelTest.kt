package com.yoezequiel.moto

import org.junit.Assert.*
import org.junit.Test

class FuelTest {
    /** Lee el mismo nivel dos veces separadas por el tiempo de estabilidad. */
    private fun FuelState.hold(bars: Int, odometer: Double, at: Long) =
        update(bars, odometer, at).update(bars, odometer, at + FuelState.STABLE_MS)

    @Test fun learnsKmPerBarBetweenDrops() {
        var s = FuelState().update(6, 100.0, 0)
        s = s.hold(5, 120.0, 1_000_000)
        assertNull("la primera bajada no mide una barra completa", s.kmPerBar)
        s = s.hold(4, 150.0, 2_000_000)
        assertEquals(30.0, s.kmPerBar!!, 0.01)
        assertEquals(110, s.range(160.0))
    }

    @Test fun ignoresSloshing() {
        val s = FuelState().update(6, 100.0, 0).update(4, 101.0, 1000).update(6, 102.0, 5000)
        assertEquals(6, s.level)
    }

    @Test fun detectsRefill() {
        val s = FuelState().update(2, 100.0, 0).hold(6, 101.0, 1000)
        assertEquals(101.0, s.fillOdometer!!, 0.01)
    }

    @Test fun consumptionBetweenFullTanks() {
        val list = listOf(
            Refill(1, 1000.0, 10.0, 0.0, true),
            Refill(2, 1100.0, 2.0, 0.0, false),
            Refill(3, 1400.0, 8.0, 0.0, true),
        )
        assertEquals(40.0, consumption(list)!!, 0.01)
        assertNull(consumption(list.take(1)))
    }
}

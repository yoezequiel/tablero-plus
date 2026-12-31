package com.yoezequiel.moto

import org.junit.Assert.*
import org.junit.Test

class ProtocolTest {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    // Paquetes reales capturados de la moto
    @Test fun decodesCapturedPackets() {
        val t = Telemetry()
            .apply(hex("54004f01c53a00460644000353014502497e00"))
            .apply(hex("51630050005501000011223344555a200057f0"))
            .apply(hex("410000520000"))
        assertEquals(11602.6, t.odometerKm!!, 0.001)
        assertEquals(6, t.fuelBars)
        assertEquals(126, t.topSpeed)
        assertEquals(9.9, t.bestSprintSeconds!!, 0.001)
        assertEquals(32, t.averageSpeed)
        assertEquals(0, t.gear)
        assertEquals(0, t.speed)
        assertEquals(0, t.rpm)
        assertEquals(3, t.apply(hex("45025603")).rideMode)
    }

    // Mensajes reales capturados de la app oficial
    @Test fun buildsSameBytesAsOfficialApp() {
        assertArrayEquals(hex("480b2200"), Protocol.clock(11, 34))
        assertArrayEquals(hex("580404000003"), Protocol.status(4, 70, 0, 3))
        assertArrayEquals("Mpiloto$".toByteArray(), Protocol.riderName("piloto"))
    }

    @Test fun textsFitOnePacket() {
        assertArrayEquals("CJose Nunez$".toByteArray(), Protocol.caller("José Núñez 🏍"))
        assertTrue(Protocol.sms("x".repeat(60)).size <= 20)
        assertTrue(Protocol.alert("y".repeat(60)).size <= 20)
        Protocol.navigation(3, 250, "Gira a la derecha en Avenida Libertador").forEach { assertTrue(it.size <= 20) }
    }

    @Test fun readsInfoButtonAndRemainingDistance() {
        assertEquals(1, Telemetry().apply(byteArrayOf('B'.code.toByte(), 1)).locationTag)
        assertEquals("3,4 km", Maps.remaining("12 min · 3,4 km · 14:30"))
        val parts = Protocol.navigation(3, 200, "Gira a la derecha", "Falta 3,4 km")
        assertArrayEquals("OFalta 3,4 km$".toByteArray(), parts[1])
    }

    @Test fun readsMapsNotification() {
        assertEquals(Triple(Maps.RIGHT, 200, "Gira a la derecha"), Maps.parse("200 m", "Gira a la derecha"))
        assertEquals(1500, Maps.meters("1,5 km"))
        assertEquals(Maps.SLIGHT_LEFT, Maps.arrowFor("Gira levemente a la izquierda"))
    }
}

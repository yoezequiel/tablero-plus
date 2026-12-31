package com.yoezequiel.moto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    @Test fun keepsEveryType() {
        val values = mapOf<String, Any>("s" to "Compa", "i" to 7, "l" to 9_000_000_000L, "f" to 1.5f, "b" to true, "set" to setOf("a", "b"))
        assertEquals(values, Backup.decode(Backup.encode(values)))
    }

    @Test fun rejectsOtherFiles() {
        assertThrows(Exception::class.java) { Backup.decode("""{"app":"otra","format":1,"data":{}}""") }
        assertThrows(Exception::class.java) { Backup.decode("hola") }
    }
}

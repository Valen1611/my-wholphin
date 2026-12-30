package com.github.damontecres.wholphin.poweroff

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TestPowerOff {
    @Test
    fun url() {
        listOf("http://192.168.1.10:8096", "https://192.168.1.10/jellyfin/").forEach {
            assertEquals("http://192.168.1.10:47801/v1/off", PowerOffService.powerOffUrl(it).toString())
        }
        assertNull(PowerOffService.powerOffUrl(null))
        assertNull(PowerOffService.powerOffUrl("not a url"))
    }

    @Test
    fun answers() {
        assertEquals(
            PowerOffService.Result.TurningOff,
            PowerOffService.parseAnswer("""{"off": true, "reasons": []}"""),
        )
        assertEquals(
            PowerOffService.Result.Refused(listOf("Ana (phone) is watching Ratatouille")),
            PowerOffService.parseAnswer("""{"off": false, "reasons": ["Ana (phone) is watching Ratatouille"]}"""),
        )
        assertThrows(Exception::class.java) { PowerOffService.parseAnswer("{}") }
    }
}

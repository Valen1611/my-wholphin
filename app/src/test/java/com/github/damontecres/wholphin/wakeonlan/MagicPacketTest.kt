package com.github.damontecres.wholphin.wakeonlan

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MagicPacketTest {
    private val mac = byteArrayOf(0x01, 0x23, 0x45, 0x67, 0x89.toByte(), 0xAB.toByte())

    @Test
    fun parseMacFormats() {
        listOf(
            "01:23:45:67:89:ab",
            "01-23-45-67-89-AB",
            "0123.4567.89ab",
            "0123456789AB",
            "  01:23:45:67:89:ab ",
        ).forEach { assertArrayEquals(it, mac, MagicPacket.parseMac(it)) }
    }

    @Test
    fun parseMacInvalid() {
        listOf("", "01:23:45:67:89", "01:23:45:67:89:ab:cd", "01:23:45:67:89:zz").forEach {
            assertNull(it, MagicPacket.parseMac(it))
        }
    }

    @Test
    fun buildPacket() {
        val packet = MagicPacket.build(mac)
        assertEquals(102, packet.size)
        (0 until 6).forEach { assertEquals(0xFF.toByte(), packet[it]) }
        (0 until 16).forEach {
            assertArrayEquals(mac, packet.copyOfRange(6 + it * 6, 12 + it * 6))
        }
    }

    @Test
    fun parseTarget() {
        assertEquals(MagicPacket.Target("255.255.255.255", 9), MagicPacket.parseTarget(""))
        assertEquals(MagicPacket.Target("192.168.1.255", 9), MagicPacket.parseTarget("192.168.1.255"))
        assertEquals(MagicPacket.Target("192.168.1.255", 7), MagicPacket.parseTarget(" 192.168.1.255:7 "))
        assertEquals(MagicPacket.Target("255.255.255.255", 7), MagicPacket.parseTarget(":7"))
        assertNull(MagicPacket.parseTarget("192.168.1.255:0"))
        assertNull(MagicPacket.parseTarget("192.168.1.255:abc"))
    }
}

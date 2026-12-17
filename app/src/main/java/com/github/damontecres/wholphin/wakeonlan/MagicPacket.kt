package com.github.damontecres.wholphin.wakeonlan

/**
 * Fork: Wake-on-LAN magic packets, see FORK_NOTES.md
 */
object MagicPacket {
    const val DEFAULT_HOST = "255.255.255.255"
    const val DEFAULT_PORT = 9

    private const val MAC_LENGTH = 6
    private const val REPEATS = 16

    private val separators = Regex("[:\\-.\\s]")

    /**
     * Parse a MAC address like `aa:bb:cc:dd:ee:ff`, `AA-BB-CC-DD-EE-FF`, `aabb.ccdd.eeff` or
     * `aabbccddeeff`
     *
     * @return the 6 bytes, or null if [input] isn't a MAC address
     */
    fun parseMac(input: String): ByteArray? {
        val hex = input.trim().replace(separators, "")
        if (hex.length != MAC_LENGTH * 2 || !hex.all { it.isHexDigit() }) return null
        return ByteArray(MAC_LENGTH) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    /**
     * 6 × `0xFF`, then the MAC 16 times
     */
    fun build(mac: ByteArray): ByteArray {
        require(mac.size == MAC_LENGTH) { "A MAC address has $MAC_LENGTH bytes" }
        val packet = ByteArray(MAC_LENGTH + MAC_LENGTH * REPEATS)
        packet.fill(0xFF.toByte(), 0, MAC_LENGTH)
        repeat(REPEATS) { mac.copyInto(packet, MAC_LENGTH + it * MAC_LENGTH) }
        return packet
    }

    data class Target(
        val host: String,
        val port: Int,
    ) {
        override fun toString() = "$host:$port"
    }

    /**
     * Parse `host` or `host:port`. Blank means [DEFAULT_HOST]:[DEFAULT_PORT]
     *
     * @return the target, or null if the port isn't valid
     */
    fun parseTarget(input: String): Target? {
        val value = input.trim()
        if (value.isEmpty()) return Target(DEFAULT_HOST, DEFAULT_PORT)
        val colon = value.lastIndexOf(':')
        if (colon < 0) return Target(value, DEFAULT_PORT)
        val host = value.substring(0, colon).trim().ifEmpty { DEFAULT_HOST }
        val port = value.substring(colon + 1).trim().toIntOrNull()?.takeIf { it in 1..65535 }
        return port?.let { Target(host, it) }
    }

    private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}

package com.mail99.mailrouter.transport

import com.mail99.mailrouter.transport.TunnelType

interface TunnelProvider {

    fun connect(): Boolean

    fun sendPacket(data: ByteArray, packetId: Long): Boolean

    fun receivePacket(timeoutMs: Long): ByteArray?

    fun isConnected(): Boolean

    fun disconnect()

    fun getType(): TunnelType

    // Для статистики (опционально)
    var onTrafficUpdated: ((Long, Long) -> Unit)?
        get() = null
        set(value) {}
}
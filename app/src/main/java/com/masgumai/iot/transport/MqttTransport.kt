package com.masgumai.iot.transport

import kotlinx.coroutines.flow.Flow

data class MqttMessage(
    val topic: String,
    val payload: ByteArray,
    val qos: Int = 0,
    val retained: Boolean = false
) {
    val payloadText: String get() = String(payload, Charsets.UTF_8)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MqttMessage) return false
        return topic == other.topic && payload.contentEquals(other.payload) && qos == other.qos && retained == other.retained
    }

    override fun hashCode(): Int {
        var result = topic.hashCode()
        result = 31 * result + payload.contentHashCode()
        result = 31 * result + qos
        result = 31 * result + retained.hashCode()
        return result
    }
}

/**
 * Antarmuka transport MQTT untuk integrasi masa depan (Home Assistant / Zigbee2MQTT / Tasmota MQTT).
 * Implementasi konkret dapat di-bind melalui Hilt tanpa mengubah driver atau kode inti.
 */
interface MqttTransport {
    suspend fun connect(
        brokerHost: String,
        port: Int = 1883,
        clientId: String,
        username: String? = null,
        password: String? = null
    ): Result<Unit>

    suspend fun publish(
        topic: String,
        payload: String,
        qos: Int = 0,
        retained: Boolean = false
    ): Result<Unit>

    fun subscribe(topicFilter: String): Flow<MqttMessage>

    suspend fun disconnect()
}

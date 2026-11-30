package com.masgumai.iot.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Device(
    val id: String,
    val name: String,
    val type: DeviceType,
    val driverId: String,
    val roomId: String? = null,
    val address: String,
    val capabilities: List<Capability>,
    val state: DeviceState = DeviceState(),
    val aliases: List<String> = emptyList(),
    val macAddress: String? = null,
    val metadata: Map<String, String> = emptyMap()
)

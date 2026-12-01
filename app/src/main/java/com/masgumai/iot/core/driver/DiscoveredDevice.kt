package com.masgumai.iot.core.driver

import com.masgumai.iot.core.model.DeviceType

data class PairingField(
    val key: String,
    val label: String,
    val hint: String = "",
    val defaultValue: String = "",
    val isSecret: Boolean = false,
    val required: Boolean = false
)

data class DiscoveredDevice(
    val tempId: String,
    val name: String,
    val type: DeviceType,
    val driverId: String,
    val address: String,
    val macAddress: String? = null,
    val modelInfo: String? = null,
    val requiresPairingInput: List<PairingField> = emptyList(),
    val rawMetadata: Map<String, String> = emptyMap()
)

data class UnsupportedDiscoveredDevice(
    val tempId: String,
    val name: String,
    val brand: String,
    val address: String,
    val modelInfo: String? = null,
    val protocolHint: String
)

data class PairingInput(
    val values: Map<String, String> = emptyMap(),
    val customName: String? = null,
    val roomId: String? = null,
    val aliases: List<String> = emptyList()
)

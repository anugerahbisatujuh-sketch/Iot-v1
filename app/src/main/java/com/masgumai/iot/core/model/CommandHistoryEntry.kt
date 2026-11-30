package com.masgumai.iot.core.model

data class CommandHistoryEntry(
    val id: String,
    val timestampMillis: Long,
    val deviceId: String,
    val deviceName: String,
    val commandText: String,
    val source: String,
    val success: Boolean,
    val errorMessage: String? = null
)

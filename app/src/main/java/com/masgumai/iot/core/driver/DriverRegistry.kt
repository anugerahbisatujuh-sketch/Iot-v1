package com.masgumai.iot.core.driver

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.merge
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DriverRegistry @Inject constructor(
    private val drivers: @JvmSuppressWildcards Set<DeviceDriver>
) {
    fun allDrivers(): List<DeviceDriver> =
        drivers.sortedWith(compareByDescending<DeviceDriver> { it.isImplemented }.thenBy { it.displayName })

    fun implementedDrivers(): List<DeviceDriver> =
        drivers.filter { it.isImplemented }.sortedBy { it.displayName }

    fun stubDrivers(): List<DeviceDriver> =
        drivers.filterNot { it.isImplemented }.sortedBy { it.displayName }

    fun getDriver(driverId: String): DeviceDriver? =
        drivers.firstOrNull { it.id == driverId }

    /**
     * Menjalankan discovery di semua driver yang sudah diimplementasikan secara paralel
     * dan menggabungkan hasilnya menjadi satu stream Flow.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun discoverAll(): Flow<DiscoveredDevice> {
        val flows = implementedDrivers().map { driver ->
            driver.discover().catch { /* Abaikan error satu driver agar driver lain tetap berjalan */ }
        }
        return if (flows.isEmpty()) kotlinx.coroutines.flow.emptyFlow() else flows.merge()
    }
}

# Panduan Pengembang — IoT by MasGum.Ai

Arsitektur **IoT by MasGum.Ai** dirancang agar penambahan perangkat smart home baru (lampu, kipas angin, saklar, CCTV, gerbang, kunci pintu, sensor, dll.) **tidak memerlukan perubahan pada kode inti maupun pembuatan layar UI baru**.

UI pada `DeviceCard` dan `VoiceCommandParser` membaca daftar `Capability` milik perangkat secara otomatis.

---

## Cara Menambah Driver Perangkat Baru (Langkah demi Langkah)

Berikut contoh lengkap menambahkan driver **Lampu HTTP Sederhana** (`SimpleHttpLampDriver`) dari nol dalam **2 langkah**:

### Langkah 1: Buat Kelas Driver Baru

Buat file baru di `app/src/main/java/com/masgumai/iot/drivers/SimpleHttpLampDriver.kt` yang mengimplementasikan `DeviceDriver` dan memanfaatkan transport yang sudah tersedia (`HttpTransport`, `UdpTransport`, `WebSocketTransport`, `IrTransport`, atau `CredentialStore`).

```kotlin
package com.masgumai.iot.drivers

import com.masgumai.iot.core.driver.DeviceDriver
import com.masgumai.iot.core.driver.DiscoveredDevice
import com.masgumai.iot.core.driver.PairingField
import com.masgumai.iot.core.driver.PairingInput
import com.masgumai.iot.core.model.Capability
import com.masgumai.iot.core.model.Command
import com.masgumai.iot.core.model.Device
import com.masgumai.iot.core.model.DeviceState
import com.masgumai.iot.core.model.DeviceType
import com.masgumai.iot.transport.HttpTransport
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SimpleHttpLampDriver @Inject constructor(
    private val httpTransport: HttpTransport
) : DeviceDriver {

    override val id: String = "simple_http_lamp"
    override val displayName: String = "Lampu HTTP Sederhana"
    override val description: String = "Kontrol lampu WiFi lokal via HTTP REST."
    override val supportedTypes: Set<DeviceType> = setOf(DeviceType.LIGHT)
    override val isImplemented: Boolean = true

    override fun discover(): Flow<DiscoveredDevice> = emptyFlow()

    override suspend fun pair(d: DiscoveredDevice, input: PairingInput): Result<Device> = runCatching {
        // Verifikasi endpoint lokal saat pairing
        httpTransport.get("http://${d.address}/status").getOrThrow()

        Device(
            id = "lamp_${UUID.randomUUID().toString().take(8)}",
            name = input.customName?.takeIf { it.isNotBlank() } ?: d.name,
            type = DeviceType.LIGHT,
            driverId = id,
            roomId = input.roomId,
            address = d.address,
            capabilities = listOf(
                Capability.OnOff,
                Capability.Dimmer(min = 0, max = 100),
                Capability.ColorTemp(minKelvin = 2700, maxKelvin = 6500)
            ),
            state = DeviceState(isOn = false, brightness = 80, colorTempKelvin = 4000, isOnline = true),
            aliases = input.aliases
        )
    }

    override suspend fun execute(device: Device, command: Command): Result<Unit> = runCatching {
        val baseUrl = "http://${device.address}"
        when (command) {
            is Command.SetPower -> {
                httpTransport.postJson("$baseUrl/power", JSONObject().put("on", command.on).toString()).getOrThrow()
            }
            is Command.SetBrightness -> {
                httpTransport.postJson("$baseUrl/brightness", JSONObject().put("level", command.level).toString()).getOrThrow()
            }
            is Command.SetColorTemp -> {
                httpTransport.postJson("$baseUrl/colortemp", JSONObject().put("kelvin", command.kelvin).toString()).getOrThrow()
            }
            Command.RefreshState -> {
                httpTransport.get("$baseUrl/status").getOrThrow()
            }
            else -> error("Perintah ${command.describeId()} tidak didukung.")
        }
    }

    override fun observeState(device: Device): Flow<DeviceState> = flow {
        while (true) {
            val res = httpTransport.get("http://${device.address}/status")
            res.onSuccess { resp ->
                val json = JSONObject(resp.body)
                emit(
                    device.state.copy(
                        isOn = json.optBoolean("on", false),
                        brightness = json.optInt("level", 100),
                        isOnline = true,
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                )
            }.onFailure {
                emit(device.state.copy(isOnline = false))
            }
            delay(10_000L)
        }
    }

    override fun requiresSecurityConfirmation(command: Command): Boolean = false

    override fun manualConnectFields(): List<PairingField> = listOf(
        PairingField(key = "token", label = "Token Lokal (Opsional)", isSecret = true)
    )
}
```

### Langkah 2: Daftarkan di Hilt Multibinding (`DriverModule.kt`)

Buka `app/src/main/java/com/masgumai/iot/di/DriverModule.kt` dan tambahkan **satu baris binding** dengan `@Binds @IntoSet`:

```kotlin
@Binds
@IntoSet
abstract fun bindSimpleHttpLampDriver(impl: SimpleHttpLampDriver): DeviceDriver
```

Selesai! Secara otomatis:
1. Driver muncul di katalog **Tambah Perangkat** dan ikut dipindai paralel oleh `DriverRegistry.discoverAll()`.
2. `DeviceCard` menggambar **Switch**, **Slider Kecerahan**, dan **Slider Temperatur Warna** secara otomatis.
3. `VoiceCommandParser` otomatis mengenali perintah suara (mis. `"nyalakan lampu tidur"`, `"atur kecerahan lampu tidur 50 persen"`).

---

## Daftar `Capability` yang Tersedia

| Capability | Parameter | Command Terkait | Kontrol UI Otomatis (`DeviceCard`) |
|---|---|---|---|
| `Capability.OnOff` | — | `Command.SetPower(on)` | Switch Daya (Menyala / Mati) |
| `Capability.Dimmer` | `min`, `max` | `Command.SetBrightness(level)` | Slider Persentase Kecerahan |
| `Capability.ColorTemp` | `minKelvin`, `maxKelvin` | `Command.SetColorTemp(kelvin)` | Slider Temperatur Warna (Warm–Cool) |
| `Capability.Color` | — | `Command.SetColor(rgbHex)` | Pemilih Warna Cepat (Swatch) |
| `Capability.Temperature` | `min`, `max`, `step` | `Command.SetTemperature(celsius)` | Stepper `-` / `+` + Indikator Suhu Ruang |
| `Capability.Mode` | `options: List<String>` | `Command.SetMode(mode)` | Deretan `FilterChip` Mode Operasi |
| `Capability.FanSpeed` | `options: List<String>` | `Command.SetFanSpeed(speed)` | Deretan `FilterChip` Kecepatan Kipas |
| `Capability.Volume` | — | `VolumeUp`, `VolumeDown`, `SetVolume`, `SetMute` | Tombol `-` / `Mute` / `+` |
| `Capability.InputSource` | `options: List<String>` | `Command.SetInputSource(source)` | Deretan `FilterChip` Input (HDMI/AV) |
| `Capability.LockUnlock` | — | `Command.SetLock(locked)` | Tombol Kunci / Buka Kunci + Proteksi Biometrik |
| `Capability.OpenClose` | — | `Command.SetOpenClose(open)` | Tombol Buka / Tutup + Proteksi Biometrik |
| `Capability.PositionPercent` | — | `Command.SetPositionPercent(percent)` | Slider Posisi Bukaan 0–100% |
| `Capability.VideoStream` | `url: String` | `StartStream`, `StopStream` | Media3 `RtspPlayerView` Live Stream |
| `Capability.VacuumControl` | `start`, `pause`, `dock` | `VacuumStart`, `VacuumPause`, `VacuumDock` | Tombol Mulai / Jeda / Kembali ke Dock |
| `Capability.SensorReading` | `unit`, `label` | `RefreshState` | Kartu Pembacaan Telemetri Sensor |

---

## Layer Transport yang Dapat Dipakai Ulang

- **`UdpTransport`**: Broadcast/multicast discovery dengan `WifiManager.MulticastLock`, unicast request/response, dan Wake-on-LAN (`sendWakeOnLan`).
- **`HttpTransport`**: GET, POST JSON, PUT JSON via OkHttp.
- **`WebSocketTransport`**: WebSocket `ws://` dan `wss://` lokal via OkHttp.
- **`MqttTransport`**: Antarmuka standar untuk implementasi broker MQTT lokal di masa mendatang.
- **`RtspPlayerView`**: Composable pemutar stream RTSP berbasis Jetpack Media3 ExoPlayer.
- **`IrTransport`**: Pembungkus aman `ConsumerIrManager` (mengecek `hasIrEmitter()` terlebih dahulu).
- **`CredentialStore`**: Penyimpanan rahasia terenkripsi menggunakan `EncryptedSharedPreferences` + Android Keystore.

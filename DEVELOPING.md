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
| `Capability.DisplayLight` | — | `Command.SetDisplayLight(on)` | Switch Lampu Display AC (`Lig`) |
| `Capability.TurboMode` | — | `Command.SetTurbo(on)` | Switch Mode Turbo AC (`Tur`) |
| `Capability.QuietMode` | — | `Command.SetQuiet(on)` | Switch Mode Senyap AC (`Quiet`) |
| `Capability.VerticalSwing` | `options` | `Command.SetVerticalSwing(mode)` | Deretan `FilterChip` Swing Atas-Bawah (`SwUpDn`) |

---

## Layer Transport yang Dapat Dipakai Ulang

- **`UdpTransport`**: Broadcast/multicast discovery dengan `WifiManager.MulticastLock`, unicast request/response (`sendAndReceiveOnWifi`), sapuan UDP subnet `/24` khusus interface `TRANSPORT_WIFI` (`sweepUdpPortOnWifi`, maks 32 paralel), pemindaian port TCP khusus WiFi, dan Wake-on-LAN (`sendWakeOnLan`).
- **`HttpTransport`**: GET, POST JSON, PUT JSON, dan POST XML (`postXml` SOAP 1.1/1.2) via OkHttp.
- **`WebSocketTransport`**: WebSocket `ws://` dan `wss://` lokal via OkHttp.
- **`MqttTransport`**: Antarmuka standar untuk implementasi broker MQTT lokal di masa mendatang.
- **`RtspPlayerView`**: Composable pemutar stream RTSP berbasis Jetpack Media3 ExoPlayer (wajib RTP-over-TCP, indikator buffering, dan reconnect otomatis).
- **`IrTransport`**: Pembungkus aman `ConsumerIrManager` (mengecek `hasIrEmitter()` terlebih dahulu).
- **`CredentialStore`**: Penyimpanan rahasia terenkripsi menggunakan `EncryptedSharedPreferences` + Android Keystore.

---

## Driver AC Gree (`GreeDriver` & `GreeProtocol`)

- **Dukungan Dual-Protokol (V1 ECB & V2 GCM)**:
  - `GreeProtocolV1`: AES-128-ECB (`a3K8Bx%2r8Y7#xDh`), amplop `pack` tanpa `tag`.
  - `GreeProtocolV2`: AES-128-GCM mengacu `greeclimate` 2.1.0+ & `homebridge-gree-airconditioner` (kunci umum `{yxAHAY_Lm6pbC/<`, nonce 12 byte tetap, AAD `qualcomm-test`, serta `pack` & `tag` terpisah dalam Base64).
  - `GreeBase64.decodeLenient` menoleransi spasi, padding `=` tidak kanonik/hilang/berlebih, serta bit padding akhir non-kanonik.
  - Deteksi otomatis: respons scan dengan field `tag` dianggap **V2**; jika dekripsi V1 gagal, driver mencoba V2. Pada layar detail AC (bagian **Lanjutan**) tersedia pilihan **Auto / V1 / V2**.
- **Penemuan & Bind Tahan Gangguan**:
  - Broadcast UDP ke `255.255.255.255:7000`; jika tidak ada hasil, otomatis menyapu unicast subnet `/24` WiFi aktif (`maxConcurrency = 32`, timeout singkat).
  - Balasan port `7000` yang gagal didekripsi tetap ditampilkan di layar **Tambah Perangkat** dengan pesan `"AC ditemukan di <IP> tetapi protokolnya belum cocok"` dan tombol **Salin laporan**.
  - Saat pairing, `scan` dan `bind` dikirim langsung tanpa jeda dengan hingga 3 kali percobaan ulang; kunci AES perangkat disimpan terenkripsi di `CredentialStore`, perintah gagal memicu 1x bind ulang otomatis, dan perubahan IP perangkat dipulihkan otomatis lewat pencocokan MAC (`cid`).
- **Kontrol Tambahan Opsional**:
  - `Lig` (`DisplayLight`), `Tur` (`TurboMode`), `Quiet` (`QuietMode`), dan `SwUpDn` (`VerticalSwing`) ditambahkan ke `Capability` perangkat **hanya jika AC melaporkannya** di respons `status`.
- **Layar Diagnosa AC Gree (`GreeDiagnosticsScreen`)**:
  - Dapat dibuka dari **Tambah Perangkat**, **Profil**, dan detail AC bagian **Lanjutan**. Menjalankan langkah berurutan `(a)`–`(g)` serta menyusun laporan aman yang dapat disalin (berisi IP, MAC, `ver`, protokol, dan status tiap langkah tanpa kunci/password/token).

---

## Driver CCTV ONVIF / RTSP (`OnvifCameraDriver`)

- **Auto-Scan 3 Jalur Paralel**:
  1. ONVIF WS-Discovery UDP multicast (`239.255.255.250:3702`, tipe `dn:NetworkVideoTransmitter`).
  2. mDNS `_rtsp._tcp.` via `NsdManager`.
  3. Pemindaian port TCP `554` dan `8554` khusus subnet `/24` dari antarmuka WiFi aktif (`TRANSPORT_WIFI`, maks konkurensi `32`, timeout `400ms`, tanpa akses seluler/eksternal).
  Hasil digabung berdasarkan alamat IP (`ONVIF` memperkaya kandidat `RTSP`).
- **Pairing & Fallback**:
  1. Jika mendukung ONVIF SOAP: `GetSystemDateAndTime` (koreksi offset jam kamera) -> `GetCapabilities` -> `GetProfiles` -> `GetStreamUri` dengan header WS-Security `UsernameToken` `PasswordDigest`.
  2. Jika non-ONVIF: menguji template RTSP umum (Hikvision `/Streaming/Channels/101`, Dahua `/cam/realmonitor?channel=1&subtype=0`, `/stream1`, `/stream2`, `/h264`) lewat `RTSP DESCRIBE` (Basic/Digest) lalu meminta pengguna memilih stream yang berhasil.
- **Privasi & Keamanan CCTV**:
  - Username, password, dan URL RTSP berautentikasi **hanya** disimpan di `CredentialStore` (tidak pernah ditulis ke database Room, log, atau `CommandHistory`).
  - Pengaturan `"Kunci tampilan CCTV dengan biometrik"` aktif secara default sebelum membuka `AppRoute.LiveView`.
  - Layar `CctvLiveViewScreen` mendukung pemilihan stream **Sub** (default hemat data) / **Utama**, mode layar penuh, serta `FLAG_SECURE` untuk memblokir screenshot.

---

## Mode Kendali Suara: Manual & Suara 24 Jam ("Halo MasGum")

1. **Mode Manual (Default)**:
   - Tidak menjalankan layanan mikrofon di latar belakang.
   - Akses cepat melalui tombol mikrofon mengambang di Beranda, **Quick Settings Tile** (`QuickTalkTileService` — `"Bicara ke MasGum"`), serta **App Shortcut statis** (`"Bicara"` di `res/xml/shortcuts.xml`).
2. **Mode Suara 24 Jam (`VoiceWakeForegroundService`)**:
   - Berjalan sebagai `@AndroidEntryPoint` Foreground Service dengan `foregroundServiceType="microphone"` hanya atas aksi pengguna saat aplikasi terlihat (kepatuhan Android 14+).
   - `VoiceBootReceiver` (`BOOT_COMPLETED` & `MY_PACKAGE_REPLACED`) tidak pernah menyalakan mikrofon dari latar belakang; hanya menampilkan notifikasi `"Ketuk untuk melanjutkan mode suara"`.
   - Notifikasi permanen berprioritas rendah menyediakan tombol `"Jeda 1 jam"` dan `"Matikan"`.
3. **Arsitektur Pluggable `WakeWordEngine`**:
   - Default: `SpeechRecognizerWakeEngine`, **wajib 100% on-device** (`SpeechRecognizer.createOnDeviceSpeechRecognizer`, `id-ID`). Mode 24 Jam menolak aktif jika pengenalan on-device / paket Bahasa Indonesia offline tidak tersedia, serta tidak pernah menyimpan atau mengunggah audio.
   - Titik ekstensi tersedia melalui `OpenWakeWordOnnxPlaceholderEngine` di `WakeWordEngine.kt` untuk engine KWS/ONNX di masa depan tanpa mengubah service atau parser.
4. **Penjaga Keamanan Perintah Sensitif (`SensitiveVoiceCommandGuard`)**:
   - Perintah sensitif (`buka gerbang`, `buka kunci pintu`, `lihat CCTV`) **tidak pernah** dieksekusi langsung dari suara latar belakang. Layanan mengirim notifikasi berprioritas tinggi yang membuka aplikasi langsung ke konfirmasi `BiometricPrompt`.

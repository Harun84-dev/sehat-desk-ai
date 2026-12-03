# SEHAT DESK Mobile (Android) — v0.1.0

Turunan dari SEHAT DESK AI 0.2.17 (desktop) untuk penggunaan **HP**: jarak, durasi, postur, pencahayaan, kedipan, dan waktu salat. Native Kotlin, tanpa Compose/AppCompat/Room/Material → APK kecil, RAM kecil.

## Pemetaan fitur desktop → HP
| Desktop | Android | Cara & biaya |
|---|---|---|
| Postur (MediaPipe pose, kamera) | **Sudut pandang** dari akselerometer; deteksi berbaring (layar menghadap bawah) | Tanpa kamera, ~0 beban |
| Jarak mata–layar (webcam) | Kamera depan **burst 8 dtk** tiap 2 mnt (bisa diatur), ML Kit face detection, kalibrasi 30 cm | Kamera mati penuh di sela burst |
| Kedipan (EAR) | Probabilitas mata terbuka ML Kit (perkiraan) | Dari burst yang sama |
| — (baru) | **Durasi layar**: sesi berkelanjutan, total harian, batas harian, peringatan larut malam | Broadcast layar nyala/mati |
| — (baru) | **Pencahayaan**: sensor cahaya + kecerahan layar → gelap/silau | Sensor ~1 Hz, hanya saat layar nyala |
| 20-20-20, jeda duduk | Notifikasi heads-up 20-20-20 (10–40 mnt) + jeda panjang 60 mnt | `SessionTracker` |
| Waktu salat Kemenag + adzan | Port `prayer.py` ke Kotlin, 19 kota, `setAlarmClock`; suara adzan = suara channel notifikasi (atur di sistem) | Tanpa GPS/internet |
| Laporan | Tabel SQLite 1 baris/menit, 30 hari; ringkasan 7 hari | ~1,5 KB/jam layar |
| Screensaver, HUD, tray, Windows installer | **Tidak dibawa** (tidak relevan di HP) | — |

## Target ukuran & memori (rancangan, belum diukur di perangkat)
- APK: perkiraan **±1,5–3 MB** (ML Kit *unbundled* hanya +~0,8 MB; bundled +~6,9 MB — sumber: dokumentasi ML Kit). Ukuran pasti tampil di log CI "Ukuran APK".
- Layar mati → sensor & timer dilepas, nol kerja. Tanpa kamera: hanya 2 sensor + timer 1 detik.
- Kamera: resolusi 480×360, ≤9 fps, `KEEP_ONLY_LATEST`, dimatikan penuh setelah burst. Tidak ada gambar disimpan.
- Tanpa izin INTERNET; `allowBackup=false`.
- Model wajah diunduh/dikelola Google Play Services (HP tanpa Play Services: fitur kamera tidak jalan; sensor & durasi tetap jalan).

## Struktur
```
app/src/main/java/id/sehatdesk/mobile/
  MainActivity.kt      UI programatik (kartu: status, kondisi, kamera, pengingat, salat, laporan, referensi)
  MonitorService.kt    foreground service: layar on/off, sensor, tick 1 dtk, burst kamera, notifikasi
  Notifier.kt  BootReceiver.kt  Refs.kt
  core/   Calc.kt (rumus + ambang T) · SessionTracker.kt · Advisor.kt (aturan saran)   ← murni Kotlin, diuji
  camera/ FaceSampler.kt (CameraX + ML Kit, burst)
  data/   Prefs.kt · Db.kt · LiveState.kt
  prayer/ PrayerTimes.kt (port Kemenag) · PrayerScheduler.kt (+PrayerReceiver)
app/src/test/.../LogicTest.kt   uji: sudut, jarak, sesi, saran, jadwal salat vs prayer.py asli
docs/REFERENSI.md               referensi + batasan
.github/workflows/build-apk.yml build APK di GitHub Actions
```

## Membuat APK
**A. Tanpa Android Studio (GitHub, seperti installer Windows):** push folder ini ke repo → *Actions → Build Android APK → Run workflow* → unduh artifact `SEHAT-DESK-Mobile-apk` (menjalankan uji unit lalu `assembleRelease`).

**B. Android Studio:** *Open* folder ini (Studio membuat Gradle wrapper sendiri) → *Build > Build APK(s)*; atau terminal `gradle :app:assembleRelease` (Gradle 8.7, JDK 17, Android SDK 34).

APK rilis ditandatangani **kunci debug** agar bisa langsung dipasang (aktifkan "pasang dari sumber tak dikenal"). Untuk Play Store: buat keystore sendiri, naikkan `targetSdk` sesuai syarat Play saat itu (tambahkan penanganan edge-to-edge di `MainActivity`), dan isi deklarasi *foreground service* (`specialUse`, `camera`).

## Cara pakai
1. Buka app → izinkan notifikasi → pantauan nyala (tanpa kamera).
2. Opsional: aktifkan kamera → izinkan → **Kalibrasi** (pegang HP 30 cm dari wajah, ukur dengan penggaris).
3. Agar kamera tetap jalan: buka app sekali setelah HP restart (Android membatasi kamera di latar belakang).
4. Matikan optimasi baterai agresif untuk app ini di HP merek tertentu (Xiaomi/Oppo/Vivo) bila service dimatikan sistem.

## Status & keterbatasan (penting)
- **Kode ini belum dikompilasi atau dijalankan di perangkat** — lingkungan saya tidak punya Android SDK/Kotlin dan tidak ada internet. Struktur, dependensi, dan logika sudah ditulis hati-hati, tetapi **kemungkinan ada galat kompilasi kecil** pada build pertama; kirim log-nya dan saya perbaiki. Uji unit (termasuk jadwal salat vs `prayer.py`) berjalan di CI.
- Akurasi jarak/kedip/postur: perkiraan (lihat `docs/REFERENSI.md`). Ambang heuristik bisa Anda ubah di `T`.
- Baterai: belum diukur; atur *Jeda antar pengukuran* kamera lebih besar bila boros.

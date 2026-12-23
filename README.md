# Shutter Remote (Bluetooth HID Camera Trigger)

Aplikasi Android (**Kotlin + Jetpack Compose**) yang mengubah HP Android menjadi **remote shutter Bluetooth** untuk mengontrol aplikasi kamera bawaan di HP lain (**Android maupun iPhone**) tanpa perlu menginstal aplikasi apa pun di HP target.

## Fitur Utama
- **Shutter Utama (Bluetooth HID Consumer Control)**: Mengirim sinyal *Volume Up* (`Usage 0xE9`) yang otomatis memicu tombol shutter di kamera bawaan Android & iPhone (mode Foto → jepret, mode Video → mulai/berhenti rekam) tanpa menyembunyikan keyboard layar HP target.
- **Timer / Countdown**: Pilihan delay `Off`, `3s`, `5s`, dan `10s` dengan animasi hitungan mundur, getaran haptic, dan pembatalan instan.
- **Intervalometer / Timelapse**: Atur interval jepret (`1–300 detik`, dengan preset `2s / 3s / 5s / 10s / 30s`), batas jumlah foto (`∞` atau jumlah tertentu), timer awal, HUD progres real-time, serta layar tetap menyala otomatis selama sesi berjalan.
- **Mirror Tombol Fisik Vol+**: Saat terhubung, menekan tombol fisik Volume Up di HP remote juga langsung memicu shutter kamera di HP target.

## Kebutuhan
- **HP Pengontrol (Remote)**: Android 9.0 (API 28) atau lebih baru dengan dukungan profil Bluetooth HID.
- **HP Target (Kamera)**: HP Android atau iPhone apa saja yang memiliki Bluetooth dan kamera bawaan (tidak perlu instal aplikasi apa pun).

## Cara Pakai
1. Buka aplikasi **Shutter Remote** di HP pengontrol dan berikan izin Bluetooth.
2. Tap status koneksi di pojok kanan atas → tekan **"Buat HP Ini Terlihat (Pairing Baru)"**.
3. Di HP target (Android / iPhone), buka **Pengaturan → Bluetooth** dan *pair* ke HP pengontrol.
4. Setelah terhubung (indikator berubah hijau), buka aplikasi **Kamera bawaan** di HP target.
5. Tekan tombol **SHUTTER** (atau mulai **Timelapse**) di HP pengontrol!

## Struktur Proyek
- `app/src/main/java/com/shutterremote/app/bluetooth/HidDescriptor.kt` — Definisi USB HID Consumer Control Descriptor (Volume Up/Down).
- `app/src/main/java/com/shutterremote/app/bluetooth/HidShutterController.kt` — Pengelola profil `BluetoothHidDevice`, koneksi perangkat, dan pengiriman sinyal shutter.
- `app/src/main/java/com/shutterremote/app/ui/ShutterViewModel.kt` — State management untuk koneksi, mode Shutter/Timelapse, countdown, dan intervalometer.
- `app/src/main/java/com/shutterremote/app/ui/ShutterRemoteScreen.kt` — Layar utama Jetpack Compose.
- `app/src/main/java/com/shutterremote/app/ui/components/ShutterButton.kt` — Tombol shutter animasi dengan ring progres timelapse & efek flash.
- `app/src/main/java/com/shutterremote/app/ui/components/DeviceConnectionSheet.kt` — Bottom sheet pairing & daftar perangkat Bluetooth terpasang.
- `app/src/main/java/com/shutterremote/app/MainActivity.kt` — Entry point, permintaan izin Bluetooth, mode discoverable, dan mirror tombol fisik Volume Up.

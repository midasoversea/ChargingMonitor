# Charging Monitor

Aplikasi Android untuk mencatat sesi pengisian daya baterai secara lokal.

## Milestone 1

- Kotlin, Jetpack Compose, MVVM-ready package separation
- Minimum Android 8.0 (API 26)
- Room database
- Deteksi sambung dan lepas charger selama monitoring service aktif
- Persentase baterai, suhu, tegangan, waktu mulai/selesai, dan durasi
- Retensi riwayat 30 hari
- Build APK debug melalui GitHub Actions

## Build

Project memakai Gradle 8.7, Android Gradle Plugin 8.5.2, dan JDK 17.

GitHub Actions membuat Gradle Wrapper saat workflow berjalan, kemudian menjalankan:

```bash
./gradlew assembleDebug
```

APK tersedia sebagai artifact `charging-monitor-debug-apk` pada workflow run yang berhasil.

## Catatan perangkat

Pada beberapa perangkat, terutama ROM dengan pengelolaan baterai agresif, sistem dapat menghentikan service latar. Aktifkan Autostart dan izinkan aktivitas latar untuk Charging Monitor bila tersedia. Force stop aplikasi akan menghentikan pemantauan sampai aplikasi dibuka kembali.

Foreground service memakai tipe `specialUse` pada Android 14+. Distribusi melalui Google Play memerlukan pemeriksaan kebijakan foreground service yang berlaku. Build awal ditujukan untuk pengujian APK langsung.

## Batasan Milestone 1

- Tidak merekonstruksi waktu kejadian yang terlewat saat service dihentikan sistem.
- Notifikasi persentase 80% dan 100%, grafik statistik, dan ekspor CSV masuk tahap berikutnya.
- Uji perangkat fisik diperlukan untuk memvalidasi perilaku pada MIUI/Android 11.

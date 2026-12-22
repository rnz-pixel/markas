# Markas

Aplikasi Android multi-akun versi lengkap, dibangun clean-room dari perilaku
publik Musenatix (repo fnatyx/musenatix hanya berisi README, gambar, dan
manifest update, tanpa source code dan tanpa lisensi, jadi tidak ada kode
atau aset yang disalin).

Package id: `id.mamin.markas`.

## Target

- Android native: Kotlin + Jetpack Compose, MVVM, Room, DataStore, WorkManager
- Support 32-bit (`armeabi-v7a`) dan 64-bit (`arm64-v8a`) lewat ABI splits,
  plus APK universal untuk sideload
- Backend fullstack untuk fitur tim: API + WebSocket + PostgreSQL
- Fitur: slot akun terpisah, Broadcast, Monitor, Sesi, Pengaturan ID/EN,
  ruang tim, mention, polling, stok konten, transfer skill, statistik,
  proxy per akun, cek IP, update dari dalam aplikasi

## Struktur

- `app/` modul Android
- `backend/` API server (Kotlin/Ktor)
- `docs/ARCHITECTURE.md` hasil analisis dan desain arsitektur
- `docs/ROADMAP.md` milestone pengerjaan
- `infra/` docker compose untuk backend + database lokal

## Build

Butuh JDK 17 dan Android SDK (platform 35, build-tools 35).

```bash
./gradlew :app:assembleRelease
# hasil: app/build/outputs/apk/release/
#   app-armeabi-v7a-release.apk  (32-bit)
#   app-arm64-v8a-release.apk    (64-bit)
#   app-universal-release.apk
```

## Git

Conventional Commits, commit kecil per fitur, `git status` bersih sebelum
laporan selesai. Keystore dan `.env` tidak pernah masuk repo.

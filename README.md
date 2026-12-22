# Markas

![Logo Markas](assets/logo-m-ungu-pink.png)

**Semua akunmu, satu tempat.**

Markas adalah aplikasi Android multi-akun Muse: setiap akun punya slot
terisolasi sendiri, lengkap dengan Broadcast, Monitor, Sesi, dan halaman
Tim. Dibangun clean-room dengan kode, nama, dan aset sendiri.

![Preview UI Markas](assets/preview-ui-markas.png)

Package id: `id.mamin.markas` · Versi saat ini: **0.3.0**

## Fitur

- Slot akun terpisah dengan WebView profile terisolasi per slot
- Avatar dan status per slot (belum login / aktif / sedang bekerja)
- Broadcast: antrean draft per slot, kirim manual dengan konfirmasi
- Monitor: statistik pemakaian lokal per slot
- Sesi: tutup sesi dan bersihkan profile per slot, mode jaga slot tetap hidup
- Halaman Tim: ruangan divisi, stok konten, daftar skill, anggota
- Bahasa Indonesia / Inggris, tema gelap / terang / sistem
- Transisi morph dan spring di seluruh UI
- Support **32-bit (`armeabi-v7a`)** dan **64-bit (`arm64-v8a`)**, plus APK universal
- Backend Supabase (Postgres + Auth + Realtime + RLS) untuk fitur tim,
  skema di `backend/supabase/schema.sql`

Tidak ada auto-approve izin di aplikasi ini. Semua persetujuan selalu
keputusan pengguna.

## Unduh

APK terbaru ada di halaman
[Releases](https://github.com/rnz-pixel/markas/releases).
Pilih varian sesuai perangkat:

- `app-armeabi-v7a-debug.apk` untuk HP 32-bit
- `app-arm64-v8a-debug.apk` untuk HP 64-bit
- `app-universal-debug.apk` untuk semua perangkat

## Build

Build resmi berjalan di GitHub Actions setiap push ke `main`
(workflow `Build Markas APK`), menghasilkan APK debug dan release
32-bit, 64-bit, dan universal beserta `checksums.txt` SHA-256.

Build lokal butuh JDK 17 dan Android SDK (platform 35, build-tools 35):

```bash
gradle :app:assembleDebug :app:assembleRelease
```

Fitur Tim membaca konfigurasi Supabase dari env saat build:
`SUPABASE_URL` (default project Markas) dan `SUPABASE_PUBLISHABLE_KEY`
(publishable key dari dashboard Supabase, bukan service_role/secret key).
Tanpa publishable key, layar Tim menampilkan status belum terhubung dan
fitur lokal tetap jalan.

APK release ditandatangani bila secret signing tersedia di CI
(`MARKAS_KEYSTORE_BASE64`, `MARKAS_KEYSTORE_PASSWORD`, `MARKAS_KEY_PASSWORD`).

## Struktur

- `app/` modul Android (Kotlin + Jetpack Compose)
- `backend/supabase/` skema database fitur tim
- `docs/ARCHITECTURE.md` desain arsitektur
- `docs/ROADMAP.md` milestone pengerjaan
- `assets/` logo dan preview UI

## Git

Repo ini dikerjakan dengan disiplin Git: `.gitignore` lengkap,
commit kecil berpesan jelas (Conventional Commits), working tree bersih
di akhir setiap batch.

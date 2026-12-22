# Markas — Handover untuk developer/AI berikutnya

## Ringkasan
Markas adalah aplikasi Android multi-akun Muse (Kotlin + Jetpack Compose),
package `id.mamin.markas`, versi 0.3.0 (versionCode 3). Repo:
https://github.com/rnz-pixel/markas — rilis v0.3.0:
https://github.com/rnz-pixel/markas/releases/tag/v0.3.0

## Yang sudah berfungsi
- Slot akun terisolasi (WebView profile per slot via androidx.webkit
  ProfileStore bila MULTI_PROFILE didukung, fallback profile bersama)
- Broadcast antrean draft persisten per slot (kirim manual oleh pengguna)
- Monitor statistik lokal, Sesi (reset/bersihkan profile), Pengaturan ID/EN,
  tema gelap/terang/sistem, mode jaga slot tetap hidup
- UI glass gradien ungu-pink-hitam, bottom nav pill melayang 4 tab,
  transisi morph/spring
- ABI splits armeabi-v7a + arm64-v8a + universal, minSdk 26, targetSdk 35
- Build resmi di GitHub Actions (gradle :app:assembleDebug :app:assembleRelease),
  heap Gradle 3GB di gradle.properties (R8 butuh itu)

## Backend yang sudah berdiri
- Supabase project: https://wwsrdagtqiqqwfbyhyxp.supabase.co
- Skema sudah ter-Run dan terverifikasi: backend/supabase/schema.sql
  (profiles, teams, team_members, rooms, messages, content_stock, skills,
  RLS aktif, realtime untuk messages)
- Publishable key diambil dari dashboard Supabase Settings > API Keys
  (key publik untuk ditanam di aplikasi). JANGAN pernah memakai
  service_role/secret key di aplikasi.
- Batch 1 fitur Tim selesai dan terverifikasi build di GitHub Actions
  (run 35, sukses, artifact APK ter-upload): klien REST Supabase ringan
  (GoTrue + PostgREST, HttpURLConnection, tanpa SDK berat) di
  data/SupabaseClient.kt dan data/TeamRepository.kt, sesi persisten di
  DataStore dengan refresh token, layar Tim berisi auth email/password +
  nama tampilan, profil, daftar tim saya, buat tim, gabung pakai ID tim,
  daftar anggota, salin ID tim, keluar. Publishable key sudah tertanam
  sebagai default BuildConfig di app/build.gradle.kts (key publik, RLS yang
  melindungi data) dan bisa dioverride lewat env SUPABASE_URL /
  SUPABASE_PUBLISHABLE_KEY. Skema live terverifikasi 2026-12-23 lewat
  Management API: 7 tabel public ada, RLS aktif di semuanya, project
  ACTIVE_HEALTHY di ap-southeast-1. Uji live auth dari aplikasi menyusul.
- Batch 2 ruangan divisi + chat terimplementasi 2026-12-23 (CI dan uji
  live menyusul): daftar/buat ruangan di detail tim, layar chat dengan
  bubble sendiri vs anggota lain, nama pengirim dari embed profiles,
  composer kirim pesan, dan polling 4 detik selama ruangan terbuka
  (LaunchedEffect, berhenti saat keluar, merge per ID tanpa duplikat,
  auto-scroll hanya bila pembaca di dekat pesan terakhir). Polling
  dipilih karena belum ada dependensi websocket; skema sudah publish
  messages ke supabase_realtime, jadi upgrade realtime websocket adalah
  langkah berikutnya bila polling terasa kurang. Riwayat chat dibatasi
  100 pesan terbaru.
- Batch 3 stok konten + daftar skill terimplementasi 2026-12-23 (CI dan
  uji live menyusul): di detail tim ada section Stok Konten dan Daftar
  Skill dengan daftar (terbaru dulu), tambah, hapus dengan konfirmasi,
  nama penambah dari embed profiles, dan salin isi konten. Sesuai skema
  saat ini: content_stock hanya title/body/created_by (tanpa status atau
  platform) dan skills hanya name/description/payload/created_by (tanpa
  kolom assignee), jadi transfer skill belum ada; itu butuh kolom
  assignee_id baru di skema dulu, jangan dikarang di klien. Placeholder
  "Segera hadir" dan string-nya sudah dihapus semua.

## Yang belum dikerjakan (prioritas)
1. Verifikasi CI Batch 2 dan 3, lalu uji live dari aplikasi: daftar,
   masuk, buat tim, gabung dari akun kedua, buat ruangan, chat dua arah
   antar akun (polling 4 detik), tambah/hapus stok konten dan skill dari
   dua akun. Transfer skill menyusul setelah skema punya kolom assignee.
2. Poles UI dari feedback pengguna sudah dikerjakan (d7e2cd0): teks kartu
   glass terbaca di tema gelap (warna konten onSurface dari tema/kartu),
   pill bottom nav gelap di tema terang, header Akun hanya wordmark
   MARKAS + tagline tanpa chip logo. Sisa: gradien tema terang
   (lavender-putih-glow pink) bila masih diinginkan.
3. Signing release: workflow sudah decode keystore dari GitHub Actions
   secrets (MARKAS_KEYSTORE_BASE64, MARKAS_KEYSTORE_PASSWORD,
   MARKAS_KEY_PASSWORD; alias default markas) dan ketiga secret sudah
   diisi pemilik 2026-12-23. Tinggal verifikasi release APK hasil CI
   benar-benar signed.
4. Fitur lokal lanjutan: urutan slot naik/turun, warna avatar, wallpaper,
   cek update dari GitHub Releases.

## Keputusan desain yang jangan diubah tanpa alasan
- Clean-room: kode/nama/aset sendiri, jangan menyalin Musenatix.
- Tidak ada auto-approve izin; semua persetujuan keputusan pengguna.
- Backend hanya untuk fitur tim; kredensial akun Muse tidak pernah ke server.
- Disiplin Git: .gitignore, commit kecil Conventional Commits, status bersih.
- APK hasil build dikirim langsung ke pemilik, bukan disuruh unduh sendiri.

## Struktur penting
- app/src/main/java/id/mamin/markas/ — MainActivity, data/, ui/
- docs/ARCHITECTURE.md, docs/ROADMAP.md
- assets/ logo dan preview UI

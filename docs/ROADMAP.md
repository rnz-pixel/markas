# Roadmap

Terakhir diperbarui 2026-12-25. Rilis terakhir v0.5.33, APK signed
langsung di GitHub Releases + checksums.txt.

## M0 Fondasi (selesai)
- [x] Analisis repo publik Musenatix
- [x] Skill fullstack_android_engineer terpasang
- [x] Scaffold proyek, .gitignore, arsitektur, git init + commit awal
- [x] Build APK 32-bit, 64-bit, dan universal di GitHub Actions
      (mesin dev tidak punya JDK/Android SDK; CI adalah verifikasi resmi)

## M1 Slot akun
- [x] CRUD slot, avatar per slot
- [x] WebView profile terisolasi per slot, buka muse.ai (fallback profile bersama di WebView lama)
- [x] Tanda akun sedang bekerja, jaga slot tetap hidup
- [x] Urutan slot (naik-turun)
- [x] Warna avatar pilihan pengguna

## M2 Broadcast, Monitor, Sesi, Pengaturan
- [x] Broadcast draft ke banyak slot dengan konfirmasi per slot
- [x] Monitor statistik lokal
- [x] Halaman Sesi, Pengaturan bahasa ID/EN, tema gelap/terang/sistem
- [x] Geser kiri-kanan antar tab (pager) dengan pill nav mengikuti jari
- [x] Header Akun hanya wordmark MARKAS, teks glass terbaca di kedua tema
- [ ] Probe pemakaian dari halaman, wallpaper

## M3 Backend dan fitur tim
- [x] Backend Supabase: auth email/password, PostgreSQL, RLS di 7 tabel
      (profiles, teams, team_members, rooms, messages, content_stock, skills)
- [x] Buat tim, gabung pakai ID tim, daftar anggota, salin ID tim
- [x] Ruang divisi + chat dua arah (polling 4 detik, riwayat 100 pesan)
- [x] Stok konten: daftar, tambah, hapus, salin isi
- [x] Daftar skill + transfer skill ke anggota (kolom assignee_id,
      status pemegang, opsi lepas tanpa pemegang)
- [x] Statistik tim: anggota, ruangan, total pesan, stok, skill,
      kontribusi per anggota, animasi count-up
- [x] Mention @nama di chat
- [x] Chat realtime websocket + polling fallback
- [x] Approval inbox manual (tidak pernah auto-approve)

## M4 Jaringan dan rilis
- [x] Signing release dari GitHub Actions secrets, checksum tiap APK
- [x] GitHub Release tiap versi, APK langsung + checksums
- [x] Update dari dalam aplikasi dengan verifikasi SHA-256
- [x] Proxy manual per akun dan semua akun
- [x] Status VPN + cek IP (Markas tidak menyediakan server VPN)

## Verifikasi yang masih menyusul
- [ ] Uji live dari aplikasi oleh pemilik: daftar/masuk, buat tim, gabung
      dari akun kedua, ruangan, chat dua arah, stok, skill + transfer,
      statistik, geser tab, kedua tema
- [ ] Embed PostgREST `profiles(display_name)` terverifikasi live
      (anggota, pesan, stok, skill creator/assignee)

## Sudah jadi setelah roadmap awal
- [x] Slot window sendiri per slot (Recents), bola pintas kapsul
- [x] Halaman web room chat di GitHub Pages (/docs)
- [x] Download/upload di dalam slot, hardening token blob
- [x] Unit test + lint di CI

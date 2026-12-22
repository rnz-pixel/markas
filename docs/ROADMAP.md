# Roadmap

## M0 Fondasi (selesai sebagian)
- [x] Analisis repo publik Musenatix
- [x] Skill fullstack_android_engineer terpasang
- [x] Scaffold proyek, .gitignore, arsitektur, git init + commit awal
- [ ] Install JDK 17 + Android SDK, build APK pertama 32-bit dan 64-bit

## M1 Slot akun
- [x] CRUD slot, avatar per slot
- [x] WebView profile terisolasi per slot, buka muse.ai (fallback profile bersama di WebView lama)
- [x] Tanda akun sedang bekerja, jaga slot tetap hidup
- [ ] Urutan slot (drag reorder)

## M2 Broadcast, Monitor, Sesi, Pengaturan
- [x] Broadcast draft ke banyak slot dengan konfirmasi per slot
- [x] Monitor statistik lokal
- [x] Halaman Sesi, Pengaturan bahasa ID/EN, tema gelap/terang/sistem
- [ ] Probe pemakaian dari halaman, wallpaper

## M3 Backend dan fitur tim
- [ ] API auth + RBAC, PostgreSQL, migrasi, health check
- [ ] Ruang divisi, mention @nama, polling
- [ ] Stok konten, daftar dan transfer skill
- [ ] Statistik aktivitas tim, approval inbox manual

## M4 Jaringan dan rilis
- [ ] Proxy manual per akun dan semua akun
- [ ] VPN (VpnService) dan cek IP
- [ ] Update dari dalam aplikasi dengan verifikasi SHA-256
- [ ] Signing release, checksum tiap APK, GitHub Release

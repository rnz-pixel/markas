# Roadmap

## M0 Fondasi (selesai sebagian)
- [x] Analisis repo publik Musenatix
- [x] Skill fullstack_android_engineer terpasang
- [x] Scaffold proyek, .gitignore, arsitektur, git init + commit awal
- [ ] Install JDK 17 + Android SDK, build APK pertama 32-bit dan 64-bit

## M1 Slot akun
- [ ] CRUD slot, avatar per slot, urutan slot
- [ ] WebView profile terisolasi per slot, buka muse.ai
- [ ] Tanda akun sedang bekerja, jaga slot tetap hidup

## M2 Broadcast, Monitor, Sesi, Pengaturan
- [ ] Broadcast draft ke banyak slot dengan konfirmasi per slot
- [ ] Monitor statistik lokal dan pemakaian
- [ ] Halaman Sesi, Pengaturan bahasa ID/EN, tema, wallpaper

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

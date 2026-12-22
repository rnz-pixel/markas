# Arsitektur

## Hasil analisis Musenatix (publik)

Sumber: github.com/fnatyx/musenatix, dicek 22 Des 2026.

- Repo hanya berisi `README.md`, `musenatix.jpg`, dan `pc-update.json`.
  Tidak ada source code, tidak ada file lisensi. APK dirilis lewat Releases.
- Jadi arsitektur internalnya tidak bisa dibaca dari Git. Yang bisa dipetakan
  adalah perilaku publiknya dari README dan catatan rilis.
- Kesimpulan perilaku: aplikasi Android membuka muse.ai di dalam slot
  akun masing-masing (WebView per slot), dengan halaman Akun, Broadcast,
  Monitor, Sesi, dan Pengaturan. Avatar per slot, bahasa ID/EN, tanda akun
  sedang bekerja, mode jaga slot tetap hidup, dan probe pemakaian token.
- Fitur terkunci di versi Free (ada di Pro): Muse Talk tim, ruangan divisi,
  mention @nama, polling, approval izin, stok konten, transfer skill,
  daftar skill, statistik aktivitas tim, proxy manual per akun dan semua
  akun, VPN dan cek IP, update langsung dari aplikasi.

Proyek ini adalah implementasi clean-room: fungsi setara dibangun dari nol
dengan kode, nama, dan aset sendiri. Fitur auto-approve izin tidak dibangun,
karena itu melewati persetujuan keamanan pengguna. Penggantinya adalah
kotak masuk approval yang tetap butuh keputusan manual pengguna.

## Desain sistem

```
Android (Kotlin + Compose)
  UI: Akun | Broadcast | Monitor | Sesi | Tim | Pengaturan
  Domain: Slot, BroadcastJob, UsageSnapshot, TeamRoom, Poll, ContentStock
  Data: Room (slot, sesi, statistik lokal), DataStore (pengaturan),
        WebView profile per slot (androidx.webkit ProfileStore)
  Worker: WorkManager untuk jaga slot, cek update, sinkron statistik
        |
        | HTTPS REST + WebSocket (fitur tim saja)
        v
Backend (Kotlin/Ktor)
  Auth + RBAC, ruang divisi, mention, polling, stok konten,
  transfer skill, statistik tim, approval inbox
        |
        v
PostgreSQL
```

Slot akun dan sesi Muse tetap lokal di perangkat. Backend hanya untuk
fitur tim, tidak menyimpan kredensial akun Muse pengguna.

## Keputusan teknis penting

- Isolasi slot: satu WebView profile per slot supaya cookie dan storage
  tidak tercampur. Perangkat/WebView lama tanpa multi-profile jatuh ke
  mode satu slot aktif dengan data directory terpisah per proses.
- Broadcast: antrean draft per slot, pengguna mengonfirmasi kirim per slot.
  Tidak ada pengiriman massal otomatis tanpa konfirmasi.
- Monitor: statistik lokal (dibuka, durasi sesi) selalu tersedia. Angka
  pemakaian dari halaman hanya dibaca saat pengguna membuka panelnya.
- Proxy: ProxyController Android bersifat global untuk WebView, jadi proxy
  per akun diterapkan saat slot aktif berganti, bukan bersamaan.
- VPN: memakai VpnService resmi Android dan hanya aktif atas izin eksplisit
  pengguna. Cek IP menampilkan IP publik sebelum dan sesudah.
- Update in-app: cek GitHub Releases, verifikasi SHA-256, pengguna yang
  menekan install. Tidak ada instalasi diam-diam.
- ABI: splits `armeabi-v7a` (32-bit) dan `arm64-v8a` (64-bit) plus universal.
  Semua library native wajib tersedia untuk kedua ABI sebelum rilis.

## Keamanan

- Tidak menyimpan password akun Muse. Login terjadi di halaman resmi
  di dalam slot.
- Token backend disimpan di EncryptedSharedPreferences / Keystore.
- Approval izin selalu manual. Tidak ada auto-approve.

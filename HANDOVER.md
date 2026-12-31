# Markas — Handover untuk developer/AI berikutnya

## Ringkasan
Markas adalah aplikasi Android multi-akun Muse (Kotlin + Jetpack Compose),
package `com.markas.app`, versi 0.3.0 (versionCode 3). Repo:
https://github.com/rnz-pixel/markas — rilis v0.3.0:
https://github.com/rnz-pixel/markas/releases/tag/v0.3.0

## Yang sudah berfungsi
- Slot akun terisolasi (WebView profile per slot via androidx.webkit
  ProfileStore bila MULTI_PROFILE didukung, fallback profile bersama)
- Broadcast antrean draft persisten per slot (kirim manual oleh pengguna)
- Monitor statistik lokal, Sesi (reset/bersihkan profile), Pengaturan ID/EN,
  tema gelap/terang/sistem, mode jaga slot tetap hidup
- UI glass gradien ungu-pink-hitam, bottom nav pill melayang 4 tab,
  transisi morph/spring, geser kiri-kanan antar tab (HorizontalPager,
  pill nav mengikuti posisi jari), header Akun hanya wordmark MARKAS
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
- Batch 2 ruangan divisi + chat terimplementasi 2026-12-23 (CI hijau
  run #51, uji live menyusul): daftar/buat ruangan di detail tim, layar chat dengan
  bubble sendiri vs anggota lain, nama pengirim dari embed profiles,
  composer kirim pesan, dan polling 4 detik selama ruangan terbuka
  (LaunchedEffect, berhenti saat keluar, merge per ID tanpa duplikat,
  auto-scroll hanya bila pembaca di dekat pesan terakhir). Polling
  dipilih karena belum ada dependensi websocket; skema sudah publish
  messages ke supabase_realtime, jadi upgrade realtime websocket adalah
  langkah berikutnya bila polling terasa kurang. Riwayat chat dibatasi
  100 pesan terbaru.
- Batch 3 stok konten + daftar skill terimplementasi 2026-12-23 (CI hijau
  run #51, uji live menyusul): di detail tim ada section Stok Konten dan
  Daftar Skill dengan daftar (terbaru dulu), tambah, hapus dengan
  konfirmasi, nama penambah dari embed profiles, dan salin isi konten.
  content_stock hanya title/body/created_by (tanpa status atau platform).
  Placeholder "Segera hadir" dan string-nya sudah dihapus semua.
- Transfer skill selesai 2026-12-23 (CI hijau run #53): kolom
  assignee_id ditambahkan ke tabel skills live lewat Management API dan
  ke schema.sql (alter idempotent). Skill menampilkan pemegangnya
  ("Dipegang [nama]" / "Belum dipegang siapa pun"), tombol Transfer
  membuka daftar anggota, ada opsi lepas tanpa pemegang. Karena skills
  kini punya dua FK ke profiles, embed PostgREST wajib menyebut FK:
  creator:profiles!skills_created_by_fkey dan
  assignee:profiles!skills_assignee_id_fkey.
- Statistik tim selesai 2026-12-23 (CI hijau run #54, count-up run #55):
  kartu di detail tim berisi jumlah anggota, ruangan, total pesan
  (dihitung server lewat Content-Range, join rooms!inner), stok, skill,
  plus kontribusi per anggota. Angka beranimasi count-up 0,9 detik dari 0
  tiap layar pertama dibuat.
- Signing release TERBUKTI 2026-12-23 (run #51 hijau, release signed):
  secret keystore yang ditempel lewat form web berulang kali rusak
  (checksum hasil decode tidak cocok), jadi secret dikirim lewat GitHub
  REST API terenkripsi sealed-box memakai fine-grained PAT pemilik
  (Secrets read/write, repo ini saja). Tiga secret aktif:
  MARKAS_KEYSTORE_BASE64, MARKAS_KEYSTORE_PASSWORD, MARKAS_KEY_PASSWORD;
  alias default markas terbukti benar. Salinan keystore lokal sudah
  dihapus. APK dikirim ke pemilik sebagai link run/artifact GitHub
  (lampiran chat tidak bisa diunduh pemilik).

## Yang belum dikerjakan (prioritas)
1. Uji live dari aplikasi oleh pemilik: daftar, masuk, buat tim, gabung
   dari akun kedua pakai ID tim, buat ruangan, chat dua arah (polling
   4 detik), tambah/hapus stok dan skill, transfer skill, statistik,
   geser antar tab, tema gelap/terang. Embed profiles belum terverifikasi
   live; bila insert sukses di database tapi respons embed error, UI bisa
   melaporkan gagal padahal data tersimpan — periksa dari pesan error
   persis di aplikasi.
2. Fitur lokal lanjutan: urutan slot naik/turun, warna avatar, wallpaper,
   cek update dari GitHub Releases.
3. Mention @nama di chat, lalu upgrade chat polling ke realtime websocket.
4. GitHub Release versi berikutnya dan bump Gradle dari 8.9.
5. Gradien tema terang (lavender-putih-glow pink) bila masih diinginkan.

## Keputusan desain yang jangan diubah tanpa alasan
- Clean-room: kode/nama/aset sendiri, jangan menyalin Musenatix.
- Tidak ada auto-approve izin; semua persetujuan keputusan pengguna.
- Backend hanya untuk fitur tim; kredensial akun Muse tidak pernah ke server.
- Disiplin Git: .gitignore, commit kecil Conventional Commits, status bersih.
- APK hasil build dikirim langsung ke pemilik, bukan disuruh unduh sendiri.

## Struktur penting
- app/src/main/java/id/mamin/markas/ (package com.markas.app) — MainActivity, data/, ui/
- docs/ARCHITECTURE.md, docs/ROADMAP.md
- assets/ logo dan preview UI

- Reset/Hapus slot logout fix 2026-12-24 (v0.5.16): WebView dihancurkan
  dari SlotActivity.webViewCache (bukan cache MarkasApp), task Recents
  slot ditutup via ActivityManager.appTasks (data markas://slot/<id>,
  finishAndRemoveTask), data dibersihkan lewat Profile instance
  (cookieManager.removeAllCookies+flush, webStorage.deleteAllData,
  geolocationPermissions.clearAll) karena deleteProfile() melempar
  IllegalStateException saat profil dipakai/sudah dimuat. Hapus slot
  menyimpan ID ke pending_profile_deletions (DataStore); MainActivity
  menghapus profil itu di awal launch berikutnya sebelum slot dibuka.
  Tes: login, Reset, buka lagi harus minta login.

- Proxy per akun tidak tersimpan fix 2026-12-24 (v0.5.17): dialog edit
  memanggil onProxyChange lalu onConfirm berurutan, keduanya menghitung
  dari list lama sehingga simpan nama menimpa simpan proxy. Sekarang
  MarkasStore.updateSlots(transform) membaca-mengubah-menulis di dalam
  satu dataStore.edit; dipakai updateSlots() MarkasApp dan onExit
  SlotActivity. Tes: isi proxy slot, Simpan, buka edit lagi, proxy ada.

- Proxy nyampur antar akun fix 2026-12-24 (v0.5.18): ProxyController
  process-wide, jadi WebView hidup bersamaan wajib satu proxy. Saat slot
  dibuka/ON_RESUME, WebView slot lain berproxy beda dihancurkan (dibuat
  ulang otomatis saat slotnya dibuka lagi), proxy slot ini diterapkan,
  loadUrl/reload hanya setelah listener set/clearProxyOverride
  (ContextCompat.getMainExecutor). Proxy terisi tapi PROXY_OVERRIDE
  tidak didukung: peringatan tampil, halaman tidak dimuat. Cek IP
  memakai java.net.Proxy yang sama bila ada proxy global.

- Slot ke-4 bikin slot ke-1 blank fix 2026-12-24 (v0.5.19): penggusuran
  cache Slot hangat menghancurkan WebView window slot lain. Sekarang
  SlotWebViewGenerations menaikkan generasi per slot tiap WebView
  digusur/dihancurkan (cache hangat maupun proxy beda), AndroidView
  di-key(generation) dan dicek saat ON_RESUME, jadi balik lewat Recents
  membuat WebView baru otomatis. Tombol Muat ulang membuat ulang bila
  WebView sudah tidak ada. Batas Slot hangat tetap dipatuhi. Tes: Slot
  hangat 1, buka A, buka B, balik A lewat Recents, halaman A tampil.

- Upload/download di muse.ai fix 2026-12-24 (v0.5.20): onShowFileChooser
  membuka createIntent() via rememberLauncherForActivityResult, callback
  tepat sekali termasuk batal (null), multi-file dari clipData. Download
  listener menyimpan http/https ke folder Download dengan cookie profil
  slot (izin storage Android <=9), blob: via JS bridge base64, data:
  didekode. Tidak memakai DownloadManager agar proxy slot tetap berlaku
  dan IP asli tidak bocor. Referensi launcher diperbarui tiap komposisi
  lewat SlotChooserHolder karena WebView dipakai ulang. Tes: lampirkan
  foto di chat Muse, download satu file.

- Tombol back keluar app fix 2026-12-24 (v0.5.21): BackHandler di
  MarkasApp menutup overlay Tim/Broadcast; di TeamScreen, back dari chat
  kembali ke detail tim (termasuk loadRooms), back dari detail kembali
  ke daftar tim. Handler lebih dalam menang.

- Jam chat tim kelebihan fix 2026-12-24 (v0.5.22): formatMessageTime
  memakai java.time.OffsetDateTime (SSS... mikrodetik tidak lagi dibaca
  milidetik), fallback substringAfter('T').take(5).

- Tiga fix slot 2026-12-24 (v0.5.23, satu file WebViewScreen):
  onRenderProcessGone membuang WebView mati dari cache, destroy, return
  true, pesan + Muat ulang membuat WebView baru; SlotActivity dibungkus
  MarkasBackground(wallpaper) dan overlay loading/error berlatar solid
  agar tema terang terbaca; kedua client dipasang ulang tiap WebView
  dipakai termasuk dari cache (progress/judul dari webView), WebView
  dibuat dengan MutableContextWrapper dan baseContext diganti saat
  dipakai ulang.

- Antrian fix 2026-12-24 (v0.5.24, digabung karena file yang sama):
  status Memuat lewat WorkingSlots object bersama (diisi SlotActivity,
  dibersihkan saat slot ditutup, label Sedang bekerja -> Memuat); input
  buat/gabung tim, ruangan, stok, skill hanya dikosongkan onSuccess;
  edge-to-edge Android 15+: safeDrawingPadding di SlotActivity,
  navigationBarsPadding di MarkasBottomBar, ACCESS_COARSE_LOCATION
  diminta bareng FINE (inset nol di Android <=14, tanpa jarak dobel).

- Proxy baru tidak kepakai di window terbuka fix 2026-12-24 (v0.5.25):
  DisposableEffect ON_RESUME kini ber-key rule efektif
  (DisposableEffect(lifecycleOwner, slot.id, rule)) agar observer tidak
  memegang slot.proxy/globalProxy lama; reload juga saat berubah dari
  tanpa proxy ke pakai proxy (liveSlotRules.containsKey dicek sebelum
  enforceProxyThen). Tes: buka slot tanpa proxy, isi proxy dari app
  utama, buka slot lagi, harus reload lewat proxy.

- Download hardening + back slot + schema 2026-12-24 (v0.5.26): cookie
  diambil di UI thread sebelum Thread; saveBase64 hanya token acak
  sekali pakai, nama file File(name).name; redirect manual, cookie tidak
  ikut domain lain; MODE_OPEN_MULTIPLE menambah EXTRA_ALLOW_MULTIPLE.
  onRelease hanya membersihkan webViewRef/cache bila === WebView itu.
  schema.sql: members_select/insert diperketat, alter publication
  dibungkus do/exception duplicate_object (file saja, tidak dijalankan
  ke database live).

- Blob token fix 2026-12-25 (v0.5.27): JS pemanggil saveBase64 kini
  membuat token UUID sekali pakai, mendaftarkannya ke pendingBlobTokens,
  dan mengirimnya sebagai argumen pertama (audit v0.5.26).

- Floating slot button 2026-12-25 (v0.5.28): header slot dihapus,
  halaman penuh di bawah status bar; tombol bulat 52dp logo app
  (drawable ic_launcher toBitmap) bisa digeser, snap tepi, posisi
  disimpan, transparan saat idle, menu Back/Reload/Open in browser;
  progress, error, proxy warning, sharedProfileWarning banner tetap.

- Bola pintas gaya demo 2026-12-25 (v0.5.29): bola 42dp (sentuh 48dp),
  ring warna slot + badge inisial, satu Animatable p spring 0.75/320
  molor jadi kapsul, glyph M->X 14 titik Canvas, item stagger,
  Back/Reload/Home + maks 3 avatar slot terakhir, Open in browser
  dihapus, loading ring, idle/press/fling spring, haptic. Home lewat
  enforceProxyThen. Posisi tersimpan tetap.

- Fix bola 2026-12-25 (v0.5.30): idle shrink transformOrigin ke tepi
  dinding; pointerInput tap key menuOpen agar X bisa menutup (sebelumnya
  capture menuOpen=false terus).

- Audit bola 2026-12-25 (v0.5.31): posisi balik setelah keyboard tutup
  (reapply fx/fy), arah lemparan menentukan dinding, drag handler key
  menuOpen, ikon reload muter dulu baru menu nutup.

- Audit bola 2 2026-12-25 (v0.5.32): pindah slot menyimpan durasi +
  sessionActive=false slot lama, loading ring hanya saat loading,
  menu nutup saat resize/approval, posisi bola per slot, urutan avatar
  stabil, label aksesibilitas, bola langsung muncul dari ukuran layar.

- Audit bola 3 2026-12-25 (v0.5.33): durasi segmen tidak dobel,
  reload token, drag sinkron + velocity smoothing, warna tema,
  kode mati dibuang, slotInitials bersama.

- Empat poin audit 2026-12-25 (v0.5.34): minify/shrink ternyata sudah
  aktif; download coroutine; unit test ProxyManager + lint config;
  ROADMAP diperbarui. Workflow CI ditambah lint+test via web UI.
  Mixed content ditahan atas keputusan user.

- Notifikasi approval 2026-12-25 (v0.5.35): ApprovalNotifier,
  channel importance high, ketuk buka slot, izin POST_NOTIFICATIONS
  diminta sekali di MarkasApp. Tetap manual, tidak auto-approve.
- Lonceng notifikasi di header Akun: badge jumlah approval pending,
  ketuk membuka daftar pending + riwayat, ketuk item membuka slot.

- UI Akun ngikutin preview 2026-12-25 (v0.5.36): header kiri
  gradasi + lonceng sejajar, kartu ringkasan cincin persen,
  label Daftar Akun, pill status, menu titik tiga (edit/naik/
  turun/reset). Navbar tetap ikon atas tulisan bawah.

- Poin 1+5 + patch slot 2026-12-25 (v0.5.37): cache update hanya
  simpan file terbaru; WebViewScreen dipecah ke SlotBall.kt +
  ApprovalUi.kt; slot terhapus tampil pesan + tombol Tutup.

- UI Tim + header 2026-12-25 (v0.5.38): kartu tim gradasi
  violet-pink seperti preview, header layar gaya preview.

- UI lebih dekat preview 2026-12-25 (v0.5.39): Broadcast/Team jadi
  ikon header, avatar gradasi, ikon gear diperbaiki.

- Patch user markas-ui-baru.patch diterapkan via git am 2026-12-26
  (v0.5.40): fix bola + redesign violet glass Akun/Tim/Pengaturan.
  Desain tidak diubah.

- Tooling 2026-12-26 (v0.5.41): detekt + ktlint (report-only dulu),
  LeakCanary debug, Paparazzi, Maestro smoke flow, Renovate config.
  Graphify terinstall lokal di mesin Muse, graph di luar repo.
- Menu slot berikon 2026-12-26 (v0.5.42): Edit/Move/Reset ada ikonnya.
- Drag & drop slot 2026-12-26 (v0.5.43): pensil edit, handle ≡,
  kartu bergetar, yang diseret mengecil+transparan, avatar squircle
  glass + pilihan bentuk Squircle/Ring/Orb per slot.
- Dialog edit samakan demo 2026-12-26 (v0.5.44): preview avatar besar.
- Samakan demo 2026-12-26 (v0.5.45): avatar glass+glow, handle dua
  garis, teks Opened lebih padat.
- Patch user 2026-12-27 (v0.5.46): tema warna, token usage, reorder fixes.
- Patch user 2026-12-27 (v0.5.47): token usage hanya di tab Akun.
- Patch user 2026-12-28 (v0.5.48): fase23 hexagon mark, finished alert,
  account shortcuts, quota reminder, quick open.
- Fix compile v0.5.48: vararg Offset dilarang, ganti List.
- Patch user 2026-12-28 (v0.5.49): unduh dari jendela akun benar-benar
  tersimpan; termasuk fix compile Brand.kt dari v0.5.48.
- Patch user 2026-12-29 (v0.5.50): progres unduh di notification shade.
- Patch user 2026-12-31 (v0.5.51): ram1, hemat memori jendela akun.
- Patch user 2026-12-31 (v0.5.52): ram2, memori jendela hangat stabil.

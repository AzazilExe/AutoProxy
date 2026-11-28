# AutoProxy (`com.autoproxy`)

Aplikasi Android ultra-ringan (pure Java, tanpa dependency eksternal) untuk mencari dan mengaktifkan proxy HTTPS tercepat otomatis dari ProxyScrape API.

## Cara Kerja
1. Mengambil daftar proxy dari `https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&timeout={angka}`.
2. Nilai `timeout` dimulai dari `1` hingga `1024` dengan kenaikan 2x (`1, 2, 4, 8, 16, 32, 64, 128, 256, 512, 1024`).
3. Setiap proxy dites menggunakan **HTTPS (`CONNECT` tunnel + TLS)** ke `https://connectivitycheck.gstatic.com/generate_204` dengan syarat respon wajib `204`.
4. Jika gagal -> lanjut ke proxy berikutnya. Jika habis -> naikkan `timeout` 2x dan ulangi.
5. Jika berhasil -> langsung aktif via VPN HTTP Proxy (`VpnService`) dan looping berhenti.

## Build via GitHub Actions
1. Upload isi ZIP ini ke repository GitHub.
2. Buka tab **Actions** -> pilih workflow **Build AutoProxy APK**.
3. Unduh APK pada bagian **Artifacts** (`AutoProxy-APK`).

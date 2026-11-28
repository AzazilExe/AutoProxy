# AutoProxy (`com.autoproxy`)

Aplikasi Android ultra-ringan (pure Java, tanpa dependency eksternal) untuk mencari dan mengaktifkan proxy HTTPS tercepat secara paralel tanpa batas thread dari ProxyScrape API.

## Cara Kerja
1. Mengambil seluruh daftar proxy langsung dari `https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies`.
2. Seluruh proxy dites secara paralel bersamaan (tanpa limit thread) ke `https://connectivitycheck.gstatic.com/generate_204` dengan syarat respon wajib `204`.
3. Proxy pertama yang paling cepat selesai dan lolos tes langsung memenangkan lomba, aktif via VPN HTTP Proxy (`VpnService`), dan seluruh tes paralel lainnya otomatis dihentikan.

## Build via GitHub Actions
1. Upload isi ZIP ini ke repository GitHub.
2. Buka tab **Actions** -> pilih workflow **Build AutoProxy APK**.
3. Unduh APK pada bagian **Artifacts** (`AutoProxy-APK`).

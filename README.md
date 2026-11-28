# AutoProxy (`com.autoproxy`)

Aplikasi Android ultra-ringan (pure Java, tanpa root, tanpa dependency eksternal) untuk mencari dan mengaktifkan proxy tercepat yang bisa mengakses `https://www.pornhub.com/` dari ProxyScrape API.

## Cara Kerja
1. Mengambil daftar proxy HTTP dari `https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http`.
2. Seluruh proxy langsung dilombakan paralel (`HEAD https://www.pornhub.com/` via HTTPS proxy).
3. Proxy pertama yang paling cepat merespons (`2xx`/`3xx`) langsung aktif via VPN HTTP Proxy (`VpnService`) dan seluruh tes lainnya otomatis dihentikan.

## Build via GitHub Actions
1. Upload isi ZIP ini ke repository GitHub.
2. Buka tab **Actions** -> pilih workflow **Build AutoProxy APK**.
3. Unduh APK pada bagian **Artifacts** (`AutoProxy-APK`).

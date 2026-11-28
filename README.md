# AutoProxy (`com.autoproxy`)

Aplikasi Android ultra-ringan (pure Java, tanpa root, tanpa dependency eksternal) untuk mencari dan mengaktifkan proxy tercepat melalui seleksi 2 tahap dari ProxyScrape API.

## Cara Kerja
1. Mengambil seluruh daftar proxy dari `https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies`.
2. **Tahap 1 (Ping Paralel):** Seluruh proxy dites TCP ping bersamaan tanpa batas thread, lalu diambil **Top 5** tercepat.
3. **Tahap 2 (Download 512 Byte):** Top 5 proxy tersebut dilombakan paralel mengunduh `https://speed.cloudflare.com/__down?bytes=512`. Proxy pertama yang selesai mengunduh 512 byte langsung aktif via VPN HTTP Proxy (`VpnService`) dan seluruh tes lainnya dihentikan.

## Build via GitHub Actions
1. Upload isi ZIP ini ke repository GitHub.
2. Buka tab **Actions** -> pilih workflow **Build AutoProxy APK**.
3. Unduh APK pada bagian **Artifacts** (`AutoProxy-APK`).

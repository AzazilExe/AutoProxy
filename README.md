# AutoProxy (`com.autoproxy`)

Aplikasi Android ultra-ringan (pure Java, tanpa dependency eksternal) untuk mencari dan mengaktifkan proxy dengan TCP ping tercepat secara paralel tanpa batas thread dari ProxyScrape API.

## Cara Kerja
1. Mengambil seluruh daftar proxy langsung dari `https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies`.
2. Seluruh proxy langsung dites **TCP ping** (`host:port`) secara paralel bersamaan tanpa limit thread.
3. Proxy dengan ping paling cepat yang pertama kali tersambung langsung memenangkan lomba, aktif via VPN HTTP Proxy (`VpnService`), dan seluruh tes paralel lainnya otomatis dihentikan.

## Build via GitHub Actions
1. Upload isi ZIP ini ke repository GitHub.
2. Buka tab **Actions** -> pilih workflow **Build AutoProxy APK**.
3. Unduh APK pada bagian **Artifacts** (`AutoProxy-APK`).

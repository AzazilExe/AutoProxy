# AutoProxy (`com.autoproxy`)

Aplikasi Android ultra-ringan (pure Java, tanpa root, tanpa dependency eksternal) untuk mencari dan mengaktifkan proxy tercepat ke `google.com` secara paralel tanpa batas thread dari ProxyScrape API.

## Cara Kerja
1. Mengambil seluruh daftar proxy dari `https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies`.
2. Seluruh proxy langsung dites paralel tanpa limit thread dengan mengirim 1x `CONNECT google.com:443 HTTP/1.1` via socket mentah dan mengecek balasan `200`.
3. Proxy dengan respon paling cepat langsung memenangkan lomba, aktif via VPN HTTP Proxy (`VpnService`), dan seluruh tes paralel lainnya otomatis dihentikan.

## Build via GitHub Actions
1. Upload isi ZIP ini ke repository GitHub.
2. Buka tab **Actions** -> pilih workflow **Build AutoProxy APK**.
3. Unduh APK pada bagian **Artifacts** (`AutoProxy-APK`).

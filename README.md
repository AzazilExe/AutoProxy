# AutoProxy (`com.autoproxy`)

Aplikasi Android ultra-ringan (pure Java, tanpa dependency eksternal) untuk mengambil daftar proxy HTTP elite SSL dari ProxyScrape, mengetes ping ke `https://www.pornhub.com/`, dan mengaktifkan proxy tercepat secara otomatis.

## Cara Kerja
1. Mengambil daftar proxy dari `https://api.proxyscrape.com/v4/free-proxy-list/get?request=display_proxies&protocol=http&anonymity=elite&ssl=yes`.
2. Mengetes ping (latensi respon HTTPS dalam milidetik) ke `https://www.pornhub.com/` secara paralel untuk seluruh proxy yang didapat.
3. Mengurutkan semua proxy yang merespon sukses (`HTTP 2xx/3xx`) dari ping tercepat ke terlambat.
4. Mengaktifkan proxy dengan ping tercepat melalui VPN HTTP Proxy (`VpnService`) dan menampilkan alamat proxy beserta latensinya (`ms`) di notifikasi & Quick Settings Tile.

## Build via GitHub Actions
1. Upload isi ZIP ini ke repository GitHub.
2. Buka tab **Actions** -> pilih workflow **Build AutoProxy APK**.
3. Unduh APK pada bagian **Artifacts** (`AutoProxy-APK`).

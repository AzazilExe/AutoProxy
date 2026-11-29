# AutoProxy

Aplikasi Android ultra-ringan (pure Java, 0 dependensi eksternal, R8 minify) untuk mencari HTTP SSL Elite proxy tercepat secara paralel penuh dan langsung menerapkannya sebagai system HTTP proxy via Android `VpnService`.

## Fitur
- **Sumber Proxy**: Mengambil daftar `ip:port` dari ProxyScrape v4 (`protocol=http&anonymity=elite&ssl=yes`).
- **Adu Kecepatan Paralel Penuh**: Menguji semua proxy secara bersamaan melalui `CONNECT` + TLS handshake + `HEAD /` ke `https://www.pornhub.com/`. Proxy pertama yang berhasil langsung dipakai dan seluruh koneksi uji lain langsung dihentikan.
- **UI Minimalis**: Hanya satu tombol **ON / OFF** di dalam aplikasi dan satu tombol **AutoProxy** di Control Center (Quick Settings Tile).
- **`classes.dex` Sangat Kecil**: Tanpa Kotlin, tanpa AndroidX, tanpa library pihak ketiga, serta aktif `minifyEnabled true` + `shrinkResources true` + `-repackageclasses ''`.

## Cara Build di GitHub
1. Ekstrak seluruh isi ZIP ini ke root repository GitHub Anda (pastikan folder `.github/workflows/build.yml` berada di root repo).
2. Commit & push ke GitHub.
3. Buka tab **Actions** → workflow **Build AutoProxy APK** akan otomatis berjalan.
4. Unduh file APK dari bagian **Artifacts → AutoProxy-APK**.

## Catatan Teknis
- Memerlukan **Android 10 (API 29) atau lebih baru** karena menggunakan [`VpnService.Builder.setHttpProxy`](https://developer.android.com/reference/android/net/VpnService.Builder).
- Saat pertama kali dinyalakan, Android akan meminta izin VPN satu kali. Setelah itu, tombol di Control Center dapat menyalakan/mematikan langsung tanpa membuka aplikasi.

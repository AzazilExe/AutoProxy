# AutoProxy (Rock-Bottom 3-Class Stock APK)

Versi batas minimum absolut untuk `classes.dex`: hanya **3 kelas total** (`a.a.A`, `a.a.S`, `a.a.T`), full stock tanpa `res/`, tanpa `BufferedReader`/`InputStreamReader`, tanpa `SSLSocket`, tanpa `ArrayList`, tanpa `java.util.concurrent.*`, tanpa lambda sintetis, dan R8 full mode tanpa tabel debug.

## Fitur
- **Adu Kecepatan Paralel Penuh**: Mengambil daftar `ip:port` dari ProxyScrape v4 via raw `InputStream` dan langsung menguji semuanya secara paralel penuh (`CONNECT` + TLS handshake + `HEAD /` ke `https://www.pornhub.com/`). Proxy tercepat langsung dipakai dan seluruh koneksi/looping lain langsung dihentikan.
- **UI Full Stock Fixed Dark**: Hanya satu slider ON/OFF bawaan Android (`android.widget.Switch`) dengan tema gelap permanen bawaan sistem (`@android:style/Theme.Material.NoActionBar`).
- **Tombol Control Center**: Quick Settings Tile bawaan sistem untuk menyalakan/mematikan langsung dari Control Center.

## Cara Build di GitHub
1. Ekstrak seluruh isi ZIP ini ke root repository GitHub Anda (pastikan `.github/workflows/build.yml` berada di root repo).
2. Commit & push ke GitHub.
3. Buka tab **Actions** → workflow **Build AutoProxy APK** akan otomatis berjalan dan menampilkan ukuran `classes.dex`.
4. Unduh APK dari **Artifacts → AutoProxy-APK**.

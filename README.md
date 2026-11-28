# AutoProxy (`com.autoproxy`)

Aplikasi Android ultra-ringan (pure Java, tanpa root, tanpa dependency eksternal) untuk mencari, memfilter berdasarkan wilayah/sub-wilayah, dan mengaktifkan proxy tercepat dari ProxyScrape API.

## Fitur Lokasi (UN M49 Regions & Subregions)
- **All** (semua negara)
- **Africa:** Eastern, Middle, Northern, Southern, Western Africa
- **Americas:** Northern America, Latin America and the Caribbean (Caribbean, Central America, South America)
- **Asia:** Central, Eastern, Southeastern, Southern, Western Asia
- **Europe:** Eastern, Northern, Southern, Western Europe
- **Oceania:** Australia and New Zealand, Melanesia, Micronesia, Polynesia
- **Antarctica**

## Cara Kerja
1. Mengambil daftar proxy HTTP sesuai lokasi yang dipilih (server-side `&country=` dengan fallback client-side JSON `ip_data.countryCode`).
2. Menjalankan tes ping paralel dan langsung menyalurkan proxy tercepat ke 5 slot tes download `https://speed.cloudflare.com/__down?bytes=512`.
3. Proxy pertama yang lolos download 512 byte langsung aktif via VPN HTTP Proxy (`VpnService`).

## Build via GitHub Actions
1. Upload isi ZIP ini ke repository GitHub.
2. Buka tab **Actions** -> pilih workflow **Build AutoProxy APK**.
3. Unduh APK pada bagian **Artifacts** (`AutoProxy-APK`).

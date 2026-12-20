# AI APK Manager (Android)

Proyek Android Studio berbasis Kotlin + Jetpack Compose.

## Fitur
- Pengaturan Base URL OpenAI-compatible, API Key, dan nama model.
- Pilih file APK atau ZIP dari penyimpanan Android.
- Kirim file ke endpoint upload khusus melalui `multipart/form-data`.
- Unduh ZIP hasil AI dari URL download khusus.
- Menampilkan respons server dan status transfer.

## Penting: kontrak endpoint
Setiap penyedia AI memiliki mekanisme upload file dan pengembalian hasil yang berbeda. Karena itu aplikasi menyediakan:
- **Base URL AI**: alamat dasar layanan OpenAI-compatible (disiapkan untuk konfigurasi/ekspansi chat API).
- **Custom Upload URL**: endpoint server yang menerima `POST multipart/form-data` dengan field:
  - `file`: berkas APK/ZIP
  - `prompt`: instruksi
  - `model`: nama model
  Header `Authorization: Bearer API_KEY`.
- **Custom Download URL**: endpoint `GET` yang mengembalikan data ZIP mentah (`application/zip`). Header Authorization Bearer dikirim bila API Key diisi.

Endpoint upload harus memproses file dan menjalankan pekerjaan AI di sisi server, lalu endpoint download menyajikan ZIP hasil. Respons upload saat ini ditampilkan sebagai teks mentah; aplikasi tidak mengasumsikan skema JSON tertentu.

## Build APK
1. Buka folder ini dengan Android Studio (versi yang mendukung Android Gradle Plugin 8.7.3).
2. Gunakan JDK 17.
3. Sinkronkan Gradle.
4. Pilih **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. APK debug biasanya ada di `app/build/outputs/apk/debug/app-debug.apk`.

## Catatan
- `INTERNET` permission sudah disertakan.
- `minSdk 26`.
- API Key tidak disimpan permanen dan akan hilang ketika aplikasi ditutup.
- Base URL OpenAI-compatible disediakan sebagai pengaturan awal; versi ini belum mengirim percakapan chat biasa ke `/chat/completions`. Jalur transfer file memakai endpoint upload/download yang dapat dikonfigurasi.
- Jangan gunakan HTTP tanpa TLS untuk API Key. Manifest menonaktifkan cleartext traffic.

# Menyiapkan Google Drive

Dilakukan sekali oleh pengembang. Pengguna aplikasi tidak perlu melakukannya.

## 1. Google Cloud

1. Buat proyek di [Google Cloud Console](https://console.cloud.google.com/), lalu aktifkan **Google Drive API** dan **Google Picker API**.
2. Di **Google Auth Platform**, isi nama aplikasi dan email dukungan, lalu pilih audiens **External**.
3. Di **Data Access**, tambahkan hanya scope `.../auth/drive.file`.
4. Selama status aplikasi *Testing*, hanya akun yang didaftarkan sebagai *test user* (maksimal 100) yang bisa masuk, dan izinnya kedaluwarsa setelah 7 hari. Ubah ke *In production* sebelum dibagikan.

## 2. Kunci penanda tangan

Google mengenali aplikasi dari nama paket dan SHA-1 kuncinya, jadi semua APK harus ditandatangani kunci yang sama.

```bash
keytool -genkeypair -v -keystore mahdan.jks -alias mahdan -keyalg RSA -keysize 4096 -validity 10000
keytool -list -v -keystore mahdan.jks -alias mahdan   # salin SHA-1
```

Simpan `mahdan.jks` di tempat aman dan jangan masukkan ke git.

Lalu buat **OAuth client** bertipe **Android** dengan paket `id.mahdan.app` dan SHA-1 tadi. Tidak ada kunci yang perlu ditulis di kode.

Untuk build dari Android Studio, buat satu klien Android lagi dengan SHA-1 debug dari `./gradlew signingReport`.

## 3. APK dari GitHub Actions

Tambahkan secret di **Settings > Secrets and variables > Actions**:

| Secret | Isi |
|---|---|
| `KEYSTORE_BASE64` | hasil `base64 -w0 mahdan.jks` |
| `KEYSTORE_PASSWORD` | kata sandi keystore |
| `KEY_ALIAS` | `mahdan` |
| `KEY_PASSWORD` | kata sandi kunci |

Tanpa secret ini APK tetap terbentuk dan bisa merekam, tetapi tidak bisa terhubung ke Drive.

## 4. Halaman tautan

Tautan yang dikirim lewat WhatsApp mengarah ke `docs/buka/`. Aktifkan **Settings > Pages**, sumber branch `main` folder `/docs`. Pada akun GitHub gratis, Pages hanya tersedia untuk repo publik.

Bila alamatnya berbeda dari `https://abdurrm.github.io/mahdan/buka/`, ubah `LINK_BASE` di `app/build.gradle.kts`.

## 5. Uji dengan dua HP

1. HP santri: rekam, hubungkan Drive, tambahkan email ustadz, lalu kirim.
2. HP ustadz: buka tautannya. Google Picker hanya menampilkan berkas itu; pilih.
3. Tandai satu kesalahan, lalu minta perbaikan.
4. Buka lagi aplikasi di HP santri. Catatannya harus muncul.

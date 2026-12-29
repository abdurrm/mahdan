# Mahdan

Aplikasi Android (Kotlin, Compose) untuk setoran hafalan Al-Qur'an. Baca `docs/arsitektur.md` sebelum mengubah alur Drive atau format komentar.

- Teks UI dan dokumen dalam bahasa Indonesia; nama di kode dalam bahasa Inggris.
- Periksa perubahan dengan `./gradlew testDebugUnitTest lintDebug assembleDebug`. `ScreensTest` menulis gambar tiap layar ke `app/build/screenshots`.
- Setoran hanya diubah lewat `SetoranDao.change`.
- Scope Google tetap `drive.file`. Menambah scope lain memicu verifikasi Google.
- Hasil AI selalu disebut dugaan, tidak mengubah status setoran, dan tidak dikirim ke ustadz.
- Jangan menambah iklan atau pelacak iklan: dilarang lisensi Muaalem.
- Jangan mengubah teks Al-Qur'an atau `AiNotice`.

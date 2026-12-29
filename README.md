# Mahdan

Aplikasi Android untuk merekam setoran hafalan Al-Qur'an, mengirimnya ke ustadz atau orang tua untuk disimak, dan memperbaiki bagian yang ditandai salah.

| Setoran | Rekam | Catatan pembimbing | Menyimak |
|---|---|---|---|
| ![Daftar setoran](docs/gambar/beranda.png) | ![Layar rekam](docs/gambar/rekam.png) | ![Detail setoran santri](docs/gambar/detail-santri.png) | ![Layar menyimak ustadz](docs/gambar/simak-ustadz.png) |

## Yang bisa dilakukan

- **Merekam hafalan**, dengan jeda dan lanjut. Nama surat dan ayat boleh diisi, boleh tidak.
- **Menyimpan di Google Drive milik pengguna.** Tidak ada server Mahdan. Setoran bisa dipulihkan di HP baru.
- **Mengirim ke ustadz atau orang tua.** Mereka mendengarkan di aplikasi yang sama, menandai detik yang salah, memilih jenis kesalahannya, lalu menerima setoran atau meminta perbaikan.
- **Merekam perbaikan** yang tertaut ke setoran asalnya.
- **Memeriksa bacaan dengan AI**, bila dinyalakan. Bawaannya mati, dan hasilnya selalu disebut dugaan.

## Menjalankan

Perlu JDK 21 dan Android SDK 37, atau Android Studio terbaru.

```bash
./gradlew testDebugUnitTest   # tes, sekaligus merender layar ke app/build/screenshots
./gradlew assembleDebug       # APK di app/build/outputs/apk/debug
```

Merekam dan memutar langsung berfungsi. Fitur lain perlu disiapkan sekali:

- Google Drive: [docs/setup-google.md](docs/setup-google.md)
- Server AI: [docs/setup-ai.md](docs/setup-ai.md)

## Dokumen

- [Arsitektur](docs/arsitektur.md)
- [Riset UI/UX](docs/riset/ui-ux.md)
- [Riset speech AI](docs/riset/speech-ai.md)
- [Rencana lanjutan](docs/rencana.md)

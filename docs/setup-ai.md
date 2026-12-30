# Menyiapkan server AI

Opsional. Tanpa ini semua fitur lain tetap berjalan.

Aplikasi memakai [Quran Muaalem](https://github.com/obadx/quran-muaalem) versi 0.4 ke atas. Baca lisensinya dulu; ringkasannya ada di [riset speech AI](riset/speech-ai.md#kewajiban-lisensi-qml-11).

```bash
uv init muaalem && cd muaalem
uv add "quran-muaalem[engine]"
uv run quran-muaalem-engine   # model, port 8000
uv run quran-muaalem-app      # API yang dipakai Mahdan, port 8001
```

Mesin memakai GPU secara bawaan (`accelerator=cuda`). Untuk mencoba tanpa GPU, atur `accelerator=cpu`; hasilnya lebih lambat.

Lalu di aplikasi: **Pengaturan > Periksa bacaan dengan AI**, isi alamat server, isi kunci API bila server memintanya, lalu aktifkan. Aplikasi memeriksa `/health` lebih dulu.

- Build rilis hanya menerima `https://`. Build debug juga menerima HTTP di jaringan lokal, misalnya `http://192.168.1.10:8001`.
- Server Muaalem tidak punya autentikasi. Jangan buka portnya langsung ke internet; pasang di belakang reverse proxy dengan pembatasan akses.
- Quran Muaalem 0.4.7 salah menghitung panjang batch: ruas di atas 7,5 detik yang diproses bersama ruas lain bisa menggagalkan semuanya (HTTP 502). Untuk batas 15 detik, atur `api.max_features = 1500` setelah membuat `QuranMuaalemAPI`.

## Lewat gerbang New API

Bila alamatnya berakhir `/v1`, misalnya `https://ollama.ub.ac.id/v1`, aplikasi memakai jalur bergaya OpenAI: `GET /v1/models` untuk pemeriksaan awal dan `POST /v1/audio/transcriptions` untuk bacaan. Kunci API dikirim sebagai `Authorization: Bearer`.

Muaalem sendiri tidak punya alamat `/v1/audio/transcriptions`. Tambahkan dengan menjalankan aplikasinya seperti ini, sebagai ganti `quran-muaalem-app`:

```bash
python -c 'from quran_muaalem.app import serve as s, main; s.app.add_api_route("/v1/audio/transcriptions", s.correct_recitation, methods=["POST"]); main()'
```

Setelah itu channel biasa di New API sudah cukup: arahkan ke server Muaalem atau GPUStack, lalu tambahkan model `muaalem-model-v3_2` (nama ini tetap di aplikasi). Susunan New API, GPUStack, lalu Muaalem ini sudah diuji di ollama.ub.ac.id.

Bila server Muaalem tidak bisa diubah, pakai channel **Advanced Custom** dengan rute `/v1/audio/transcriptions` ke `/correct-recitation`, tanpa konverter. Cara ini belum diuji.

Lalu buat token yang hanya boleh memakai model itu. Jangan menanam token di APK atau repo.

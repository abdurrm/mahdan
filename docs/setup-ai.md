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

Lalu di aplikasi: **Pengaturan > Periksa bacaan dengan AI**, isi alamat server, dan aktifkan. Aplikasi memeriksa `/health` lebih dulu.

- Build rilis hanya menerima `https://`. Build debug juga menerima HTTP di jaringan lokal, misalnya `http://192.168.1.10:8001`.
- Server Muaalem tidak punya autentikasi. Jangan buka portnya langsung ke internet; pasang di belakang reverse proxy dengan pembatasan akses.

# Riset speech AI

Diteliti Desember 2026.

**Kesimpulan:** pakai [Quran Muaalem](https://github.com/obadx/quran-muaalem) lewat server, bawaan mati, dan sebut hasilnya "dugaan". Belum ada model yang cukup andal untuk menggantikan ustadz.

> Kode, README, dan lisensi Muaalem dibaca langsung. Kartu model di Hugging Face juga dibaca langsung, tetapi angkanya klaim pembuat model; belum ada yang kami uji sendiri. Makalah arXiv hanya terbaca lewat ringkasan pencarian, jadi cek ulang sebelum dikutip.

## Dua jenis model

**Pengenal kata** seperti Whisper menjawab "ayat apa yang dibaca". Ia cocok untuk mendeteksi ayat terlewat, tetapi cenderung menuliskan ayat yang benar walaupun bacaannya keliru. Mad dan ghunnah tidak terlihat dalam teks.

**Pengenal fonem** menjawab "bunyi apa yang terdengar", termasuk panjang mad dan sifat huruf. Inilah yang dibutuhkan untuk mengoreksi tajwid.

## Pilihan

| Model | Keluaran | Lisensi | Catatan |
|---|---|---|---|
| **[Quran Muaalem v3.2](https://huggingface.co/obadx/muaalem-model-v3_2)** (dipilih) | Fonem, 10 sifat huruf, dan daftar kesalahan dengan nama hukum tajwid | QML 1.1 | 606 juta parameter. Punya server siap pakai. Butuh sekitar 1,5 GB memori GPU, atau CPU. Hanya riwayat Hafs. |
| **[HisnLabs Tajweed v2](https://huggingface.co/Hisnlabs/tajweed-v2)** (calon mesin di perangkat) | Cara tiap kata dibaca, termasuk panjang mad | Apache 2.0 | 20,6 juta parameter, ONNX 23 MB. Hafs dan Warsh. Teks ayatnya harus diketahui, paling lama 30 detik. |
| [Muaalem FastConformer](https://huggingface.co/obadx/muaalem-fastconformer-base-v1) | Fonem | QML 1.1 | 110 juta parameter, tersedia resmi dalam TFLite. Cadangan untuk mesin di perangkat. |
| [FastConformer-Quran](https://huggingface.co/Muno459/fastconformer-quran) | Teks dan modul tajwid | NPL 1.1 | Harus minta izin untuk mengunduh. |
| [Whisper base Quran (Tarteel)](https://huggingface.co/tarteel-ai/whisper-base-ar-quran) | Teks ayat | Apache 2.0 | WER 5,75% menurut kartu modelnya, set ujinya tidak disebut. Tidak menilai tajwid. |

### Mengapa server dulu, bukan di perangkat

HisnLabs v2 cukup kecil untuk HP dan suara santri tidak perlu keluar. Namun mesin aturannya masih Python sehingga harus ditulis ulang ke Kotlin, dan ia menuntut teks ayat, padahal surat di Mahdan opsional. Muaalem menemukan ayatnya sendiri dan langsung mengembalikan daftar kesalahan. `RecitationAnalyzer` memisahkan mesin dari aplikasi supaya bisa diganti nanti.

## Seberapa bisa dipercaya

Angka-angka ini mengukur hal yang berbeda, jadi jangan dibandingkan langsung:

- Muaalem melaporkan galat fonem [0,21% pada data ujinya dan 1,94% pada qdat_bench](https://arxiv.org/pdf/2509.00094). Data latihnya berasal dari qari mahir.
- HisnLabs v2 melaporkan galat fonem 7,0% pada QDAT (159 pembelajar, dinilai manusia), dibanding 4,9% untuk Muaalem. Pada bacaan qari yang benar, 3,6–8,9% kata tetap diberi catatan. Data suara perempuan dan anaknya terbatas.
- Pada lomba terbuka [Iqra'Eval 2025](https://aclanthology.org/2025.arabicnlp-sharedtasks.61/), sistem peserta untuk mendeteksi salah baca umumnya mencapai F1 sekitar 0,32–0,47. Satu tim melaporkan 0,71 dengan data uji yang tampaknya berbeda. Presisinya rendah: salah satu sistem hanya 0,20, artinya sebagian besar peringatannya keliru.

Muaalem tidak tercatat dalam hasil Iqra'Eval yang kami temukan. Akurasinya pada anak-anak, pemula, dan rekaman HP yang bising **belum diketahui**. Karena itu di aplikasi:

- hasil AI terpisah dari catatan ustadz dan berjudul "Dugaan AI";
- hasil AI tidak pernah dikirim ke ustadz dan tidak mengubah status setoran;
- ruas yang tidak dikenali dilaporkan "tidak dinilai", bukan dianggap benar.

Sebelum disebarkan luas, uji dengan 30–50 rekaman santri yang sudah dinilai ustadz, lalu hitung berapa peringatan yang benar.

## Cara integrasinya

1. Audio didekode menjadi PCM 16 kHz mono.
2. Rekaman dipotong di jeda (waqaf). Server menolak audio di atas 15 detik dengan HTTP 413, dan menganggap akhir ruas sebagai tempat berhenti.
3. Tiap ruas dikirim ke `POST /correct-recitation`. Server menemukan sendiri letak ayatnya, sehingga setoran tanpa nama surat tetap bisa diperiksa.
4. Server hanya memberi posisi fonem. Waktunya diperkirakan dari posisi itu di dalam ruas.

## Kewajiban lisensi QML 1.1

- Peringatan AI harus tampil dalam bahasa aplikasi **dan** bahasa Arab, sebelum pemakaian pertama dan sesudahnya. Teks resminya ada di Pengaturan.
- Aplikasi tidak boleh memuat iklan atau pelacak iklan.
- Bila fitur berbayar, harus ada opsi gratis bagi yang tidak mampu.
- Tidak boleh dipasarkan sebagai pengganti guru.

## Kategori kesalahan

Pembagian jali dan khafi dalam aplikasi mengikuti kitab tajwid:

- **Lahn jali** merusak bentuk kata, baik maknanya berubah maupun tidak, misalnya mengganti harakat pada أنعمتَ. Di aplikasi: Huruf dan Harakat. ([Ghayatul Murid, hlm. 41](https://shamela.ws/book/7311/52); [Kaifa Taqra'ul Qur'an, hlm. 9](https://shamela.ws/book/38033/6))
- **Lahn khafi** menyalahi kaidah tajwid tanpa merusak bentuk kata, misalnya meninggalkan ghunnah, memendekkan mad, atau meninggalkan idgham dan ikhfa. Di aplikasi: Mad, Ghunnah, dan Hukum tajwid. ([Hidayatul Qari 1/54](https://shamela.ws/book/22869/42); [Al-Wajiz, hlm. 2](https://shamela.ws/book/5464/2))
- **Makhraj & sifat** tidak diberi tingkat. Huruf yang berubah menjadi huruf lain termasuk jali, sedangkan pengucapan yang kurang sempurna termasuk khafi; ustadz yang menentukannya lewat penjelasan.

Pemetaan ini perlu disetujui seorang ustadz sebelum rilis.

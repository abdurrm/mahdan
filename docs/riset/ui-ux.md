# Riset UI/UX

Diteliti Desember 2026 dari halaman toko aplikasi, dokumentasi produk, dan jurnal, lewat pencarian web. Belum ada wawancara dengan santri atau ustadz.

## Temuan

**Celahnya ada di penyimak manusia.** [Tarteel](https://apps.apple.com/us/app/-/id1391009396), [QariAI](https://play.google.com/store/apps/details?id=app.qari.ai), dan [Ayafy](https://play.google.com/store/apps/details?id=com.ayafy.app) berpusat pada koreksi AI. [Quamus Tahfidz](https://apps.apple.com/id/app/id6462849666) membantu guru mencatat nilai makhraj, tajwid, dan kelancaran. Kami tidak menemukan aplikasi yang memungkinkan ustadz menandai detik tertentu pada rekaman santri.

**Setoran jarak jauh sudah terjadi di WhatsApp.** [Penelitian di pesantren](https://jurnal.ilmubersama.com/index.php/sudo/article/download/2116/1111/13319) mencatat setoran masih dikelola lewat WhatsApp. Kebiasaan itu dipakai, bukan dilawan: tautan setoran dikirim lewat WhatsApp dan dibuka dari sana.

**Komentar pada gelombang suara sudah menjadi pola umum.** [SoundCloud](https://press.soundcloud.com/172655-soundcloud-brings-comments-to-the-waveform-on-mobile), [Pibox](https://support.pibox.com/en/articles/7238939-comment-right-on-the-waveform), dan [Framebird](https://framebird.io/help/shares/timestamped-comments) menaruh penanda di gelombang, dengan daftar catatan di bawahnya. Menekan penanda memutar bagian itu.

**Yang dinilai di pesantren** umumnya makhraj, sifat huruf, ghunnah, mad, serta lahn jali dan khafi, ditambah kelancaran.

## Keputusan desain

| Situasi | Desain |
|---|---|
| Santri ingin segera menyetor | Tombol Rekam selalu terlihat. Surat dan ayat opsional, bisa diisi sebelum, saat, atau sesudah merekam. |
| Santri membaca dari hafalan, tidak melihat layar | Layar tetap menyala, penghitung besar, gelombang bergerak sebagai tanda suara masuk. |
| Telepon masuk atau aplikasi ditinggal | Rekaman dijeda, tidak hilang. Keluar meminta konfirmasi. |
| Ustadz menyimak sambil memegang HP dengan satu tangan | Satu tombol besar "Tandai di 00:52" di bagian bawah. Rekaman berhenti sendiri. |
| Ustadz menekan setelah kesalahan terdengar | Potongan otomatis dimulai 3 detik sebelum tombol ditekan, dan bisa digeser. |
| Mengetik terasa berat | Cukup pilih jenis kesalahan; penjelasan opsional. |
| Mad dan ghunnah sulit dinilai pada kecepatan normal | Kecepatan 0,75× dan 0,5×, serta tombol mundur 5 detik. |
| Santri memperbaiki bacaan | Menekan catatan memutar potongannya saja. Catatan bisa dicentang setelah dilatih. |
| Status tidak boleh hanya dibedakan warna | Setiap status punya teks. Penanda ustadz berbentuk segitiga, penanda AI titik. |
| AI bisa keliru | Dugaan AI terpisah di bawah catatan pembimbing, dengan peringatan. Tidak ada skor angka. |

Kami sengaja tidak memakai skor, peringkat, atau streak. Itu mudah ditambahkan nanti, tetapi sulit ditarik setelah santri terbiasa mengejar angka alih-alih memperbaiki bacaan.

## Yang perlu diuji ke pengguna

1. Apakah ustadz bisa membuka setoran pertamanya dari tautan WhatsApp tanpa dibantu? Langkah Google Picker paling berisiko.
2. Apakah mundur 3 detik sudah pas untuk menangkap kesalahan?
3. Apakah istilah lahn jali dan khafi dipahami orang tua, atau hanya ustadz?

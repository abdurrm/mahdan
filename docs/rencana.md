# Rencana lanjutan

Urut menurut pentingnya.

1. **Uji Drive dan Picker di dua HP sungguhan** ([langkahnya](setup-google.md#5-uji-dengan-dua-hp)). Bagian ini belum bisa diuji otomatis.
2. **Uji AI dengan rekaman santri yang sudah dinilai ustadz**, untuk mengetahui berapa peringatan yang benar.
3. **Persetujuan ustadz** atas kategori kesalahan dan istilah di layar.
4. **Catatan suara dari ustadz**, supaya ia bisa mencontohkan bacaan yang benar. Ini kemungkinan lebih berguna daripada teks.
5. **AI di perangkat** dengan HisnLabs Tajweed v2 (ONNX, Apache 2.0): suara tidak keluar dari HP dan tidak perlu server. Mesin aturannya perlu ditulis ulang ke Kotlin, dan surat harus diisi dulu ([alasannya](riset/speech-ai.md#mengapa-server-dulu-bukan-di-perangkat)).
6. **Teks ayat di layar menyimak**, dari [Tanzil](https://tanzil.net/) dengan atribusi dan tanpa perubahan teks.
7. **Push instan** lewat server kecil, bila jeda satu jam terasa terlalu lama.
8. **Merekam dengan layar mati** lewat foreground service.

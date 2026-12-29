# Arsitektur

## Keputusan utama

| Keputusan | Alasan | Konsekuensi |
|---|---|---|
| Kotlin dan Jetpack Compose, khusus Android | Sasarannya APK. Perekaman, dekode audio, dan pekerjaan latar memakai API Android langsung. | iOS perlu proyek terpisah. |
| Tanpa backend | Penyimpanan sudah di Drive pengguna. Tidak ada biaya server dan tidak ada suara anak yang kami simpan. | Tidak ada push instan; lihat "Batasan". |
| Scope `drive.file` saja | Google menggolongkannya non-sensitif, jadi tidak perlu penilaian keamanan seperti `drive.readonly`. | Berkas kiriman orang lain harus dipilih sekali di Google Picker. |
| Catatan ustadz disimpan sebagai komentar Drive | `comments.create` menerima `drive.file`. Komentar menempel pada berkas milik santri, jadi santri bisa membacanya tanpa langkah tambahan. | Format komentar menjadi kontrak data (lihat di bawah). |
| AI di balik antarmuka `RecitationAnalyzer` | Mesin sekarang berupa server; mesin di perangkat bisa menyusul tanpa mengubah layar. | Pengguna perlu alamat server Muaalem. |
| Dependensi dirakit manual di `Container` | Hanya sekitar enam objek. Hilt 2.61 dilaporkan bermasalah dengan metadata Kotlin baru. | Bila modul bertambah banyak, tinjau lagi. |

## Alur setoran

```mermaid
sequenceDiagram
    actor S as Santri
    participant HS as Mahdan di HP santri
    participant D as Drive santri
    participant HU as Mahdan di HP ustadz
    actor U as Ustadz
    S->>HS: Rekam, pilih ustadz
    HS->>D: Unggah audio, izin "commenter" untuk ustadz
    D-->>U: Email berisi tautan
    S-->>U: Tautan lewat WhatsApp (opsional)
    U->>HU: Buka tautan
    HU->>D: Pilih berkas di Picker (sekali per berkas), unduh
    U->>HU: Tandai kesalahan, minta perbaikan
    HU->>D: Tulis komentar
    HS->>D: Ambil komentar
    HS-->>S: Notifikasi dan catatan pada gelombang suara
    S->>HS: Rekam perbaikan
```

Peran melekat pada setoran, bukan pada akun. Ustadz yang juga menyetor hafalan memakai aplikasi yang sama.

## Susunan kode

```
domain/   Model, daftar surat, format komentar, tautan. Tidak menyentuh jaringan atau UI.
audio/    Perekam, pemutar, dekoder, dan pemotong di waqaf.
ai/       Antarmuka penilai bacaan dan klien Muaalem.
drive/    Izin Google, REST Drive v3, dan sinkronisasi.
data/     Room dan DataStore.
work/     WorkManager (sinkronisasi, analisis AI) dan notifikasi.
ui/       Layar Compose. Tiap layar dipisah dari ViewModel-nya agar bisa dirender di tes.
```

Room adalah sumber kebenaran untuk UI. Layar menulis ke Room, lalu `SyncWorker` menyamakannya dengan Drive ketika ada jaringan, sehingga aplikasi tetap bisa dipakai saat luring. Semua perubahan setoran lewat `SetoranDao.change` agar layar dan pekerja latar tidak saling menimpa.

## Format komentar

```
[00:12–00:15] Mad · Lahn khafi
Kurang panjang, tahan 4 harakat.
#mahdan1 id=… k=MAD s=12300 e=15000
```

- Baris awal terbaca manusia, jadi orang tua bisa membacanya di Drive tanpa memasang Mahdan.
- Komentar yang ditulis tangan di Drive juga masuk ke aplikasi. Stempel seperti `1:05` dikenali.
- `id` mencegah catatan terkirim dua kali saat koneksi putus.
- Keputusan ditulis sebagai `#mahdan1 v=NEEDS_FIX` atau `v=ACCEPTED`. Keputusan dari pemilik berkas diabaikan.
- Ubah angka pada `#mahdan1` bila formatnya berganti secara tidak kompatibel.

## Privasi

- Rekaman hanya ada di HP dan Drive pemiliknya, serta HP pembimbing yang ia pilih.
- Pembimbing mendapat peran "commenter": bisa mendengar dan berkomentar, tidak bisa mengubah rekaman.
- Tautan setoran tidak memberi akses; Drive tetap memeriksa akun. Id berkas ada di fragmen URL, sehingga tidak terkirim ke GitHub Pages.
- Suara dikirim ke server AI hanya bila AI dinyalakan **dan** pengguna menekan Periksa. Ustadz tidak bisa mengirim rekaman santri ke AI.
- Build rilis menolak HTTP tanpa enkripsi.

## Batasan yang diketahui

- **Masukan tidak datang seketika.** Drive diperiksa saat aplikasi dibuka dan kira-kira tiap jam di latar. Push instan butuh server pengirim (Cloud Functions hanya tersedia di paket Blaze).
- **Picker di Android perlu diuji di perangkat.** Dokumentasi Google menyatakan didukung lewat `AuthorizationRequest`, tetapi ada proyek lain yang melaporkan kesulitan. Bila gagal, jalan cadangannya adalah halaman Picker web di Custom Tab.
- **Perekaman dijeda saat aplikasi ke latar.** Merekam dengan layar mati perlu foreground service.

## Sumber

- [Scope Google Drive](https://developers.google.com/workspace/drive/api/guides/api-specific-auth)
- [Google Picker untuk aplikasi desktop dan seluler](https://developers.google.com/workspace/drive/picker/guides/desktop-mobile-picker)
- [comments.create](https://developers.google.com/workspace/drive/api/reference/rest/v3/comments/create), [permissions.create](https://developers.google.com/workspace/drive/api/reference/rest/v3/permissions/create)
- [Otorisasi di Android](https://developer.android.com/identity/authorization)
- [Harga Firebase](https://firebase.google.com/pricing)
- Laporan kesulitan Picker di Android: [polhem-md #268](https://github.com/polhem-dev/polhem-md/pull/268)

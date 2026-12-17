# AgriPadi

AgriPadi adalah aplikasi manajemen produksi padi berbasis **Scala 3**. Aplikasi
menyediakan antarmuka web menggunakan Cask serta antarmuka CLI sederhana.
Data disimpan di SQLite dan dapat digunakan kembali setelah aplikasi dijalankan
kembali.

## Teknologi

- Scala 3.9.0
- sbt 1.13.0
- Cask 0.9.7
- SQLite melalui `sqlite-jdbc`
- HTML, CSS, dan JavaScript

## Persyaratan

- JDK 21
- sbt 1.13.0
- Browser modern
- Koneksi internet saat dependency pertama kali diunduh

Periksa instalasi dari terminal:

```powershell
java -version
sbt --version
```

## Menjalankan Aplikasi Web

1. Buka terminal di folder utama proyek.
2. Jalankan aplikasi:

```powershell
sbt run
```

3. Tunggu server Cask aktif, lalu buka:

```text
http://localhost:8080
```

4. Masuk menggunakan akun awal:

```text
Username: admin
Password: admin
```

Tekan `Ctrl+C` pada terminal untuk menghentikan server.

Database dan tabel SQLite akan dibuat otomatis pada:

```text
data/agripadi.db
```

## Menjalankan CLI

Versi CLI lama tetap tersedia sebagai alternatif. Jalankan dari folder proyek:

```powershell
sbt "runMain cli.run"
```

CLI menggunakan data awal sementara di memori dan tidak terhubung ke perubahan
yang disimpan pada database web. Gunakan aplikasi web sebagai antarmuka utama.

## Fitur Utama

### Autentikasi

- Login dengan akun admin.
- Penyimpanan sesi melalui cookie.
- Logout dan perlindungan halaman serta API setelah masuk.

### Dashboard

- Ringkasan target panen, total panen, biaya, pendapatan, laba, dan HPP.
- Persentase pencapaian target produksi.
- Estimasi musim produksi menuju target.
- Ringkasan stok gudang berdasarkan GKP, GKG, dan GKL.
- Ringkasan produktivitas serta laba bersih setiap lahan.

### Manajemen Lahan

- Melihat daftar lahan beserta luas, lokasi, dan keterangan.
- Menambah lahan baru.
- Mengubah data lahan.
- Menghapus lahan.
- Melihat hasil panen, distribusi, produktivitas, dan laba per lahan.
- Menghitung perkiraan kebutuhan pupuk dan benih berdasarkan luas lahan.

### Pencatatan Biaya

- Mencatat biaya untuk lahan tertentu atau biaya umum.
- Mendukung kategori pupuk, tenaga kerja, dan perawatan.
- Menampilkan tanggal, lahan, kategori, keterangan, dan nominal.
- Menghitung total biaya dan biaya per lahan secara otomatis.

### Pencatatan Panen

- Memilih lahan dan kualitas gabah: GKP, GKG, atau GKL.
- Mencatat berat panen dalam kilogram.
- Mengatur target panen dan persentase distribusi.
- Membagi panen otomatis menjadi bagian distribusi penjualan dan stok gudang.
- Menggunakan harga patokan CSV sebagai harga awal.

### Penjualan

- Melakukan penjualan dari stok gudang yang masih tersedia.
- Memilih batch panen dan kualitas gabah.
- Mengatur jumlah serta harga penjualan.
- Mengurangi stok gudang berdasarkan transaksi.
- Memperbarui pendapatan dan laba dashboard.

### Gudang dan Kualitas Gabah

- Menampilkan total stok aktif beserta berat GKP, GKG, dan GKL.
- Menampilkan harga patokan gabah bulan Desember 2024.
- Memisahkan stok berdasarkan batch panen dan kualitas.

### Halaman Tambahan

- `/about` berisi penjelasan dan petunjuk penggunaan aplikasi.

## Halaman Web

| Halaman | Fungsi |
| --- | --- |
| `/login` | Masuk ke aplikasi |
| `/dashboard` | Ringkasan produksi, keuangan, stok, dan lahan |
| `/fields` | CRUD lahan dan produktivitas |
| `/cost` | Catat serta lihat rincian biaya |
| `/harvest` | Catat panen dan distribusi otomatis |
| `/sales` | Catat penjualan dari stok gudang |
| `/warehouse` | Lihat stok gabah berdasarkan kualitas |
| `/about` | Informasi dan penjelasan fitur |

## Konfigurasi Database dan Harga

Data aplikasi tersimpan permanen di `data/agripadi.db`. Database, data awal,
tabel, akun admin, dan harga kualitas diinisialisasi saat aplikasi dimulai.

Dataset harga gabah berada pada:

```text
src/main/resources/data/harga-gabah.csv
```

Aplikasi membaca harga bulan Desember 2024 untuk GKP, GKG, dan GKL. Harga
gabah yang diisi pada formulir panen atau penjualan dapat disesuaikan sebelum
transaksi disimpan.

Untuk menggunakan lokasi database lain, jalankan aplikasi dengan property:

```powershell
sbt "-Dagripadi.db=C:\path\ke\agripadi.db" run
```

## Struktur Proyek

```text
src/main/
├── resources/
│   ├── static/
│   │   ├── app.js
│   │   └── style.css
│   ├── templates/
│   │   ├── dashboard.html
│   │   ├── fields.html
│   │   ├── cost.html
│   │   ├── harvest.html
│   │   ├── sales.html
│   │   ├── warehouse.html
│   │   └── about.html
│   └── data/harga-gabah.csv
└── scala/
    ├── cli/cliapp.scala
    ├── logic/agrilogic.scala
    ├── model/agrimodel.scala
    ├── repository/DatabaseStore.scala
    └── web/AgripadiServer.scala
```

## Mengubah Tampilan

- Struktur halaman: `src/main/resources/templates/`
- Tampilan dan responsivitas: `src/main/resources/static/style.css`
- Interaksi dashboard dan pemanggilan API:
  `src/main/resources/static/app.js`

Setelah mengubah resource tampilan, jalankan ulang `sbt run`.

## Perintah Pengembangan

Kompilasi:

```powershell
sbt compile
```

Menjalankan pengujian:

```powershell
sbt test
```

Menjalankan ulang untuk pengembangan:

```powershell
sbt run
```

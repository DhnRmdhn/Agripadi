# AgriPadi

AgriPadi adalah aplikasi web manajemen produksi padi berbasis **Scala 3**, **Cask**,
SQLite, HTML, CSS, dan JavaScript. Sistem mengelola lahan, biaya, panen, distribusi,
penjualan, stok gudang, kualitas padi, serta target produksi.

## Persyaratan

- Java Development Kit (JDK) 21
- sbt 1.13 atau versi yang ditentukan proyek
- Koneksi internet saat pertama kali mengunduh dependency

## Menjalankan Aplikasi Web

Buka terminal pada folder proyek, lalu jalankan:

```powershell
sbt run
```

Setelah server berjalan, buka:

```text
http://localhost:8080
```

Login awal:

```text
Username: admin
Password: admin
```

Tekan `Ctrl + C` untuk menghentikan server.

## Database dan Dataset

- Data aplikasi disimpan permanen pada `data/agripadi.db`.
- Database dibuat otomatis saat aplikasi pertama dijalankan.
- Dataset harga gabah berada pada `src/main/resources/data/harga-gabah.csv`.
- Harga patokan diambil dari bulan Desember 2024 untuk GKP, GKG, dan GKL.
- Harga patokan dapat diedit pada formulir penjualan sebelum transaksi disimpan.

## Menjalankan CLI Lama

Program CLI tetap tersedia dan dapat dijalankan secara terpisah:

```powershell
sbt "runMain cli.run"
```

## Halaman Web

| Halaman | Fungsi |
| --- | --- |
| `/login` | Login pertama kali |
| `/dashboard` | Ringkasan target, distribusi, biaya, penjualan, dan stok |
| `/fields` | CRUD daftar lahan dan detail produktivitas |
| `/cost` | Catat biaya dan lihat rincian biaya |
| `/harvest` | Catat panen dengan kualitas dan distribusi otomatis |
| `/sales` | Jual sisa stok gudang dengan patokan harga kualitas |
| `/warehouse` | Lihat total stok dan berat per kualitas |
| `/about` | Pengenalan umum aplikasi dan penjelasan fungsi fitur |

## Struktur Proyek

```text
src/
└── main/
    ├── resources/
    │   ├── static/
    │   │   ├── app.js       # Interaksi frontend
    │   │   └── style.css    # Styling dashboard
    │   └── templates/       # Halaman login dan fitur
    └── scala/
        ├── cli/             # Program CLI lama
        ├── logic/           # Fungsi perhitungan fungsional
        ├── model/           # Model data immutable
        ├── repository/      # SQLite dan import dataset CSV
        └── web/             # Server Cask dan endpoint API
```

## Mengedit Tampilan

Tampilan dapat diedit secara langsung tanpa mengubah backend:

- Struktur halaman: `src/main/resources/templates/`
- Warna, tata letak, dan desain responsif: `src/main/resources/static/style.css`
- Perilaku dashboard dan pemanggilan API: `src/main/resources/static/app.js`

Setelah mengubah file tampilan, jalankan ulang `sbt run` agar resource terbaru
dibaca oleh server.

## Endpoint API Utama

Semua endpoint API mengembalikan JSON. Respons berhasil menggunakan format
`{"ok": true, "data": ...}` dan respons gagal menggunakan
`{"ok": false, "error": "..."}`.

| Method | Endpoint | Fungsi |
| --- | --- | --- |
| `POST` | `/api/login` | Login dan membuat sesi |
| `POST` | `/api/logout` | Logout |
| `GET` | `/api/dashboard` | Mengambil ringkasan dan daftar lahan |
| `POST` | `/api/lahan` | Menambah lahan |
| `PUT` | `/api/lahan/:id` | Mengubah lahan |
| `DELETE` | `/api/lahan/:id` | Menghapus lahan |
| `POST` | `/api/parameter` | Mengubah target panen dan persentase distribusi |
| `POST` | `/api/panen` | Mencatat panen dan distribusi otomatis |
| `POST` | `/api/penjualan` | Menjual sisa stok gudang |
| `POST` | `/api/biaya` | Mencatat biaya |

## Fitur Dashboard Web

Dashboard web mencakup fitur operasional yang sebelumnya tersedia di CLI:

- **Fitur 4 - Catat Biaya:** memilih lahan atau biaya umum, lalu mencatat pupuk,
  tenaga kerja, atau perawatan.
- **Fitur 5 - Rincian Biaya:** menampilkan tabel biaya periode aktif beserta
  tanggal, lahan, kategori, keterangan, dan nominal.
- **Daftar Lahan:** halaman khusus untuk menambah, mengubah, menghapus, serta
  melihat produktivitas dan total distribusi setiap lahan.
- **Fitur 6 - Catat Panen:** memilih lahan, kualitas, dan memasukkan jumlah hasil panen.
  Persentase distribusi yang aktif akan otomatis dijual dengan harga yang
  dimasukkan, sedangkan sisanya masuk stok gudang.
- **Fitur 7 - Catat Penjualan:** memilih batch panen yang masih memiliki stok,
  kualitas padi, dan harga patokan. Penjualan manual hanya dapat mengambil stok
  gudang yang tersisa setelah distribusi otomatis.
- **Stok Gudang:** menampilkan total stok dan berat GKP, GKG, serta GKL.

Setiap transaksi akan memperbarui ringkasan dashboard, laba, stok, dan detail
lahan secara otomatis.

## Perintah Pengembangan

Kompilasi proyek:

```powershell
sbt compile
```

Menjalankan pengujian:

```powershell
sbt test
```

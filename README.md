# AgriPadi

AgriPadi adalah aplikasi manajemen produksi padi berbasis **Scala 3** dan **Cask**.
Program ini menggabungkan dashboard web dengan logika bisnis untuk mengelola lahan,
produktivitas, kebutuhan input, biaya, panen, penjualan, stok, distribusi, dan
proyeksi pencapaian target.

## Persyaratan

- Java Development Kit (JDK) 21
- sbt 1.13 atau versi yang ditentukan oleh proyek
- Koneksi internet saat pertama kali mengunduh dependency

## Menjalankan Aplikasi Web

Buka terminal pada folder proyek, lalu jalankan:

```powershell
sbt run
```

Setelah server berhasil dijalankan, buka:

```text
http://localhost:8080
```

Server akan tetap berjalan di terminal. Tekan `Ctrl + C` untuk menghentikannya.

> Data aplikasi saat ini disimpan di memori. Data akan kembali ke data awal ketika
> server dihentikan atau dijalankan ulang.

## Menjalankan CLI Lama

Program CLI tetap tersedia dan dapat dijalankan secara terpisah:

```powershell
sbt "runMain cli.run"
```

## Struktur Proyek

```text
src/
└── main/
    ├── resources/
    │   ├── static/
    │   │   ├── app.js       # Interaksi frontend
    │   │   └── style.css    # Styling dashboard
    │   └── templates/
    │       └── dashboard.html
    └── scala/
        ├── cli/             # Program CLI lama
        ├── logic/           # Fungsi perhitungan fungsional
        ├── model/           # Model data immutable
        └── web/             # Server Cask dan endpoint API
```

## Mengedit Tampilan

Tampilan dapat diedit secara langsung tanpa mengubah backend:

- Struktur halaman: `src/main/resources/templates/dashboard.html`
- Warna, tata letak, dan desain responsif: `src/main/resources/static/style.css`
- Perilaku dashboard dan pemanggilan API: `src/main/resources/static/app.js`

Setelah mengubah file tampilan, jalankan ulang `sbt run` agar resource terbaru
dibaca oleh server.

## Endpoint API

Semua endpoint API mengembalikan JSON. Respons berhasil menggunakan format
`{"ok": true, "data": ...}` dan respons gagal menggunakan
`{"ok": false, "error": "..."}`.

| Method | Endpoint | Fungsi |
| --- | --- | --- |
| `GET` | `/` | Menampilkan halaman dashboard |
| `GET` | `/static/:file` | Memuat file CSS atau JavaScript |
| `GET` | `/api/dashboard` | Mengambil ringkasan dan daftar lahan |
| `POST` | `/api/lahan` | Menambah lahan |
| `PUT` | `/api/lahan/:id` | Mengubah lahan |
| `DELETE` | `/api/lahan/:id` | Menghapus lahan |
| `POST` | `/api/parameter` | Mengubah target panen dan persentase distribusi |
| `POST` | `/api/panen` | Mencatat hasil panen |
| `POST` | `/api/penjualan` | Mencatat penjualan |
| `POST` | `/api/biaya` | Mencatat biaya |

## Perintah Pengembangan

Kompilasi proyek:

```powershell
sbt compile
```

Menjalankan pengujian:

```powershell
sbt test
```

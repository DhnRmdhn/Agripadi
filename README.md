# AgriPadi

AgriPadi adalah aplikasi web untuk mengelola produksi padi, lahan, biaya,
panen, penjualan, dan stok gabah. Aplikasi dibuat dengan Scala 3, Cask, dan
SQLite.

## Teknologi

- Scala 3.9.0
- sbt 1.13.0
- Cask 0.9.7 untuk server web
- SQLite melalui `sqlite-jdbc`
- HTML, CSS, dan JavaScript

## Menjalankan aplikasi di Windows

### 1. Pasang kebutuhan

Pastikan perangkat sudah memiliki:

- [Git for Windows](https://git-scm.com/download/win)
- [JDK 21](https://adoptium.net/temurin/releases/?version=21)
- sbt launcher dari [situs resmi sbt](https://www.scala-sbt.org/download/). Proyek ini menggunakan sbt 1.13.0, sesuai `project/build.properties`.
- Browser modern dan koneksi internet untuk mengunduh dependency saat pertama kali dijalankan

Buka PowerShell baru lalu periksa Java dan sbt:

```powershell
java -version
sbt --version
```

Pastikan Java yang aktif adalah versi 21 dan sbt tersedia. Jika Java yang
muncul bukan versi 21, atur `JAVA_HOME` ke folder JDK 21 dan pastikan
`%JAVA_HOME%\bin` berada di `Path`, lalu buka terminal baru.

### 2. Clone repository

Buka PowerShell di folder tempat Anda ingin menyimpan proyek, lalu jalankan:

```powershell
git clone https://github.com/DhnRmdhn/Agripadi.git
cd Agripadi
```

### 3. Jalankan server

Dari folder proyek, jalankan:

```powershell
sbt run
```

Pada penggunaan pertama, sbt akan mengunduh Scala dan dependency proyek serta
mengompilasi aplikasi. Tunggu sampai proses selesai dan biarkan terminal tetap
terbuka selama aplikasi digunakan.

### 4. Buka aplikasi dan masuk

Buka browser ke alamat berikut:

```text
http://localhost:8080
```

Masuk menggunakan akun awal:

```text
Username: admin
Password: admin
```

Alamat utama akan mengarahkan Anda ke halaman login. Setelah berhasil masuk,
aplikasi membuka dashboard. Untuk menghentikan server, kembali ke terminal dan
tekan `Ctrl+C`.

## Jika aplikasi tidak bisa dijalankan

### PowerShell menampilkan `sbt is not recognized`

Error ini berarti PowerShell belum menemukan sbt. Biasanya sbt belum diinstal,
atau folder sbt belum masuk ke `Path`. Ini bukan error dari kode aplikasi.

1. Instal sbt untuk Windows dari [halaman unduhan resmi](https://www.scala-sbt.org/download/).
   Jika tersedia, gunakan installer Windows (`.msi`) lalu ikuti langkah
   instalasinya.
2. Tutup semua jendela PowerShell dan buka yang baru agar perubahan `Path`
   terbaca.
3. Periksa apakah sbt sudah ditemukan:

   ```powershell
   sbt --version
   ```

4. Jika masih tidak dikenali, cari file `sbt.bat` di folder instalasi sbt.
   Tambahkan **folder yang berisi `sbt.bat`** ke `Path` pengguna:
   - Buka Start dan cari **Edit environment variables for your account**.
   - Pilih `Path` pada bagian **User variables**, lalu klik **Edit** dan **New**.
   - Masukkan lokasi folder `bin` tempat `sbt.bat` berada. Contoh lokasi bisa
     berupa `C:\Program Files\sbt\bin`; gunakan lokasi sebenarnya di komputer.
   - Simpan perubahan, lalu tutup dan buka kembali PowerShell.
5. Pastikan perintah berikut menampilkan versi sbt, lalu jalankan aplikasi dari
   folder repository:

   ```powershell
   sbt --version
   cd "D:\code #\Agripadi"
   sbt run
   ```

Untuk menguji perubahan `Path` sementara pada jendela PowerShell yang sedang
terbuka, gunakan folder sebenarnya yang berisi `sbt.bat`:

```powershell
$env:Path += ";C:\Program Files\sbt\bin"
sbt --version
```

Perubahan sementara tersebut hanya berlaku untuk jendela PowerShell itu.

- **Versi Java salah:** proyek memerlukan JDK 21. Periksa dengan
  `java -version`; jika ada beberapa Java, gunakan `where.exe java` untuk
  melihat yang ditemukan Windows. Atur `JAVA_HOME` ke folder JDK 21 dan
  pastikan `%JAVA_HOME%\bin` berada di `Path`, kemudian buka terminal baru.
- **Dependency gagal diunduh:** pastikan koneksi internet tersedia lalu coba
  lagi dengan `sbt run`.
- **Port 8080 sudah digunakan:** hentikan aplikasi lain yang menggunakan port
  tersebut, lalu jalankan ulang `sbt run`.

## Penjelasan aplikasi

AgriPadi membantu petani atau pengelola usaha tani mencatat dan memantau
kegiatan produksi padi dalam satu aplikasi. Data lahan, biaya, hasil panen,
penjualan, dan persediaan gabah diolah menjadi ringkasan produksi serta
keuangan. Aplikasi tersedia melalui web; antarmuka CLI juga tersedia sebagai
alternatif untuk mencoba sebagian proses.

### Fitur aplikasi

| Halaman | Fitur |
| --- | --- |
| `/login` | Login menggunakan akun aplikasi. Halaman utama `/` mengarahkan pengguna ke login atau dashboard. |
| `/dashboard` | Ringkasan target dan hasil panen, biaya, pendapatan, laba, HPP, stok gudang, serta produktivitas lahan. |
| `/fields` | Melihat, menambah, mengubah, dan menghapus lahan; melihat produktivitas dan estimasi kebutuhan pupuk serta benih. |
| `/cost` | Mencatat biaya pupuk, tenaga kerja, atau perawatan untuk lahan tertentu maupun biaya umum. |
| `/harvest` | Mencatat panen berdasarkan lahan dan kualitas gabah (GKP, GKG, atau GKL), lalu membagi hasil sesuai persentase distribusi. |
| `/sales` | Mencatat penjualan dari batch panen yang tersedia dan memperbarui jumlah stok serta pendapatan. |
| `/warehouse` | Melihat persediaan gabah berdasarkan batch dan kualitas. |
| `/about` | Informasi dan petunjuk penggunaan aplikasi. |

Harga awal kualitas gabah diambil dari
`src/main/resources/data/harga-gabah.csv`. Pengguna dapat menyesuaikan harga
saat mencatat transaksi.

### Rincian fitur

#### Autentikasi

- Login dengan akun awal admin.
- Sesi login disimpan melalui cookie.
- Halaman dan API yang memerlukan login dilindungi; pengguna dapat logout.

#### Dashboard

- Menampilkan target panen, total panen, biaya, pendapatan, laba, dan HPP.
- Menampilkan persentase pencapaian target dan estimasi musim menuju target.
- Merangkum stok gudang berdasarkan kualitas GKP, GKG, dan GKL.
- Membandingkan produktivitas dan laba bersih setiap lahan.

#### Manajemen lahan

- Melihat luas, lokasi, dan keterangan setiap lahan.
- Menambah, mengubah, dan menghapus data lahan.
- Melihat hasil panen, distribusi, produktivitas, dan laba per lahan.
- Menghitung perkiraan kebutuhan pupuk dan benih berdasarkan luas lahan.

#### Pencatatan biaya

- Mencatat biaya untuk lahan tertentu atau sebagai biaya umum.
- Mendukung kategori pupuk, tenaga kerja, dan perawatan.
- Menampilkan tanggal, lahan, kategori, keterangan, serta nominal biaya.
- Menghitung total biaya dan biaya per lahan.

#### Pencatatan panen

- Memilih lahan dan kualitas gabah: GKP, GKG, atau GKL.
- Mencatat berat panen dalam kilogram.
- Mengatur target panen dan persentase distribusi.
- Membagi hasil panen ke penjualan dan stok gudang sesuai persentase.
- Menggunakan harga dari dataset CSV sebagai harga awal yang dapat disesuaikan.

#### Penjualan dan gudang

- Mencatat penjualan dari stok batch panen yang masih tersedia.
- Memilih batch panen dan kualitas gabah, lalu menentukan jumlah serta harga.
- Memperbarui stok, pendapatan, dan laba dashboard setelah transaksi.
- Melihat stok aktif menurut batch dan kualitas, termasuk berat GKP, GKG, dan GKL.
- Menampilkan harga patokan gabah Desember 2024.

Halaman `/about` menyediakan penjelasan dan petunjuk penggunaan aplikasi.

## Konsep functional programming

Konsep functional programming (FP) terutama digunakan pada lapisan aturan
bisnis di `logic/agrilogic.scala`. Data dan fungsi disusun agar perhitungan
mudah diuji dan perubahan state dapat ditelusuri.

- **Pure function (fungsi murni):** perhitungan seperti `hitungProduktivitas`,
  `labaBersih`, `hitungDistribusi`, dan `kategoriProduktivitas` menghasilkan
  nilai dari input tanpa mengubah database atau state global.
- **Immutability (data tidak diubah langsung):** model menggunakan `case class`
  dan koleksi immutable seperti `List`. Operasi CRUD menghasilkan `AppState`
  baru dengan `state.copy(...)`, bukan mengubah state lama.
- **Algebraic data types dan pattern matching:** `enum` seperti
  `KategoriProduktivitas` dan `JenisGudang`, serta varian `KategoriBiaya`,
  mewakili pilihan domain. `match` dipakai untuk menangani tiap jenis secara
  eksplisit.
- **`Either` untuk hasil dan validasi:** operasi seperti `tambahLahan`,
  `catatPanen`, dan `catatPenjualan` mengembalikan `Either[String, AppState]`.
  `Left` membawa pesan kesalahan, sedangkan `Right` membawa state baru yang
  valid.
- **Higher-order function dan lambda:** `saring` menerima fungsi predikat dan
  `hitungSemua` menerima fungsi transformasi. Keduanya menggunakan fungsi
  sebagai nilai dan dapat digunakan ulang untuk berbagai jenis data.
- **Transformasi koleksi:** `map`, `filter`, `sortBy`, dan rangkaian
  transformasi digunakan untuk menyaring, menghitung, serta mengurutkan data
  lahan, panen, biaya, dan penjualan.
- **Komposisi fungsi:** `rencanaPupuk` dan `rencanaBenih` menyusun fungsi
  perhitungan dasar dengan `andThen` untuk menambahkan cadangan 10%.
- **Tail recursion:** `totalHasil` dan `musimMenujuTarget` menggunakan
  rekursi ekor dengan anotasi `@tailrec` untuk memproses daftar atau proyeksi
  musim.
- **`Option` untuk data yang mungkin tidak ada:** pencarian batch panen dan
  data terkait menggunakan `Option` agar kondisi data tidak ditemukan dapat
  ditangani secara eksplisit.

Aplikasi ini **tidak sepenuhnya pure functional**: server web, cookie, dan
akses SQLite tetap memiliki efek samping. Efek tersebut berada di lapisan
web/repository, sedangkan aturan dan kalkulasi bisnis dipusatkan di lapisan
logic.

## Konfigurasi database dan harga

Database SQLite dibuat otomatis di `data/agripadi.db` saat server pertama kali
dijalankan. Data tersebut tetap tersedia saat aplikasi dijalankan kembali.
Tabel, data awal, akun admin, dan harga kualitas diinisialisasi saat aplikasi
dimulai. Folder dan file database ini bersifat lokal dan tidak perlu
dimasukkan ke repository.

Dataset harga gabah berada di:

```text
src/main/resources/data/harga-gabah.csv
```

Aplikasi menggunakan harga patokan bulan Desember 2024 untuk GKP, GKG, dan
GKL. Harga pada formulir panen dan penjualan dapat disesuaikan sebelum
transaksi disimpan.

Untuk memakai lokasi database lain, jalankan aplikasi dengan property:

```powershell
sbt "-Dagripadi.db=C:\data\agripadi.db" run
```

## Perintah pengembangan

Jalankan perintah berikut dari folder proyek:

```powershell
sbt compile
sbt test
sbt run
```

Antarmuka CLI alternatif dapat dijalankan dengan:

```powershell
sbt "runMain cli.run"
```

CLI adalah antarmuka alternatif dengan data awal di memori. Perubahannya tidak
terhubung ke database yang digunakan aplikasi web; gunakan web sebagai
antarmuka utama untuk data persisten.

## Struktur aplikasi

```text
.
├── build.sbt                         # Versi Scala dan dependency
├── project/
│   └── build.properties              # Versi sbt
└── src/main/
    ├── resources/
    │   ├── data/
    │   │   └── harga-gabah.csv       # Dataset harga awal
    │   ├── static/
    │   │   ├── app.js                # Interaksi halaman dan API
    │   │   └── style.css             # Tampilan dan layout
    │   └── templates/
    │       ├── login.html
    │       ├── dashboard.html
    │       ├── fields.html
    │       ├── cost.html
    │       ├── harvest.html
    │       ├── sales.html
    │       ├── warehouse.html
    │       └── about.html
    └── scala/
        ├── cli/
        │   └── cliapp.scala          # Antarmuka CLI alternatif
        ├── logic/
        │   └── agrilogic.scala       # Aturan bisnis dan kalkulasi
        ├── model/
        │   └── agrimodel.scala       # Model dan tipe data domain
        ├── repository/
        │   └── DatabaseStore.scala   # Inisialisasi dan akses SQLite
        └── web/
            └── AgripadiServer.scala  # Server Cask, halaman, dan API
```

## Mengubah tampilan

- Template halaman: `src/main/resources/templates/`
- CSS, tampilan, dan responsivitas: `src/main/resources/static/style.css`
- JavaScript untuk interaksi halaman dan pemanggilan API:
  `src/main/resources/static/app.js`

Setelah mengubah resource tampilan, jalankan ulang `sbt run`.

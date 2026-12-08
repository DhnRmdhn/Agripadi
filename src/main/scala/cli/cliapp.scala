package cli

import model.*
import logic.AgriLogic.*
import java.time.LocalDate
import scala.io.StdIn.readLine
import scala.annotation.tailrec

object CliApp:

  def initialState: AppState =
    val p1 = PeriodeTanam("P1", "MT-1 2026", 10, 2026)
    val l1 = Lahan("L1", "Sawah Blok Utara", 1.5, "Sumbersari")
    val l2 = Lahan("L2", "Sawah Blok Selatan", 2.0, "Patrang")
    AppState(
      periodeAktifId  = p1.id,
      daftarPeriode   = List(p1),
      daftarLahan     = List(l1, l2),
      daftarBiaya     = List.empty,
      daftarPanen     = List.empty,
      daftarPenjualan = List.empty
    )

  @tailrec
  def loop(state: AppState): Unit =
    println(s"\n=== AGRIPADI [Periode Aktif: ${state.periodeAktifId}] ===")
    println("1. Lihat Daftar Lahan & Kebutuhan Input")
    println("2. Tambah Lahan Baru")
    println("3. Hapus Lahan")
    println("4. Catat Biaya (Pilih Lahan -> Pupuk / Tenaga Kerja / Perawatan)")
    println("5. Lihat Rincian Biaya & Total per Lahan")
    println("6. Catat Hasil Panen")
    println("7. Catat Penjualan Gabah")
    println("8. Dashboard Keuangan, HPP & Proyeksi Target")
    println("0. Keluar")
    print("Pilih menu: ")

    readLine().trim match
      case "1" =>
        state.daftarLahan.foreach { l =>
          println(f"- [${l.id}] ${l.nama} (${l.luasHa}%.2f Ha) | Est. Pupuk: ${rencanaPupuk(l.luasHa)}%.0f kg, Benih: ${rencanaBenih(l.luasHa)}%.0f kg")
        }
        loop(state)

      case "2" =>
        print("ID Lahan: "); val id = readLine().trim
        print("Nama Lahan: "); val nama = readLine().trim
        print("Luas (Ha): "); val luas = readLine().trim.toDoubleOption.getOrElse(0.0)
        print("Lokasi: "); val lok = readLine().trim
        tambahLahan(state, Lahan(id, nama, luas, lok)) match
          case Right(next) => println("Berhasil menambah lahan."); loop(next)
          case Left(err)   => println(s"Gagal: $err"); loop(state)

      case "3" =>
        print("Masukkan ID Lahan yang dihapus: ")
        hapusLahan(state, readLine().trim) match
          case Right(next) => println("Lahan dihapus."); loop(next)
          case Left(err)   => println(s"Gagal: $err"); loop(state)

      case "4" =>
        println("\nPilih Lahan untuk pencatatan biaya:")
        state.daftarLahan.foreach(l => println(s"- [${l.id}] ${l.nama} (${l.luasHa} Ha)"))
        print("Masukkan ID Lahan (kosongkan jika biaya umum): ")
        val inputLahan = readLine().trim
        val lahanOpt   = if inputLahan.isEmpty then None else Some(inputLahan)

        print("Kategori (1=Pupuk, 2=Tenaga Kerja, 3=Perawatan): ")
        val detailOpt: Option[KategoriBiaya] = readLine().trim match
          case "1" =>
            print("Jumlah (kg): "); val kg = readLine().trim.toDoubleOption.getOrElse(-1.0)
            print("Harga/kg: "); val h = readLine().trim.toDoubleOption.getOrElse(-1.0)
            Some(KategoriBiaya.Pupuk(kg, h))
          case "2" =>
            print("Jumlah hari: "); val hr = readLine().trim.toIntOption.getOrElse(-1)
            print("Upah/hari: "); val u = readLine().trim.toDoubleOption.getOrElse(-1.0)
            Some(KategoriBiaya.TenagaKerja(hr, u))
          case "3" =>
            print("Nominal (Rp): "); val nom = readLine().trim.toDoubleOption.getOrElse(-1.0)
            Some(KategoriBiaya.Perawatan(nom))
          case _ => None

        detailOpt match
          case Some(detail) =>
            print("Keterangan: "); val ket = readLine().trim
            val biaya = Biaya(s"B-${state.daftarBiaya.size + 1}", state.periodeAktifId, lahanOpt, LocalDate.now(), ket, detail)
            catatBiaya(state, biaya) match
              case Right(next) => println("Biaya tercatat."); loop(next)
              case Left(err)   => println(s"Gagal: $err"); loop(state)
          case None =>
            println("Kategori tidak valid."); loop(state)

      case "5" =>
        println("\n--- RINCIAN BIAYA PERIODE AKTIF ---")
        val biayaAktif = state.daftarBiaya.filter(_.periodeId == state.periodeAktifId)
        if biayaAktif.isEmpty then
          println("Belum ada biaya yang dicatat.")
        else
          biayaAktif.foreach { b =>
            val namaLahan = b.lahanId
              .flatMap(id => state.daftarLahan.find(_.id == id).map(l => s"[${l.id}] ${l.nama}"))
              .getOrElse("Umum / Non-Lahan")
            println(f"- [${b.id}] $namaLahan | ${b.keterangan} (${b.tanggal}) : Rp${b.hitungTotal}%,.0f")
          }
          println("\nRekap Total Biaya per Lahan:")
          state.daftarLahan.foreach { l =>
            println(f"- [${l.id}] ${l.nama}: Rp${biayaPerLahan(state, l.id)}%,.0f")
          }
        loop(state)

      case "6" =>
        println("\nDaftar Lahan:")
        state.daftarLahan.foreach(l => println(s"- [${l.id}] ${l.nama}"))
        print("ID Lahan: "); val lId = readLine().trim
        print("Jumlah Panen (kg): "); val kg = readLine().trim.toDoubleOption.getOrElse(0.0)
        val p = Panen(s"PN-${state.daftarPanen.size + 1}", state.periodeAktifId, lId, LocalDate.now(), kg)
        catatPanen(state, p) match
          case Right(next) =>
            println(s"Panen tercatat (${p.id}). Rekomendasi penyimpanan: ${tentukanPenyimpanan(kg)}")
            loop(next)
          case Left(err) => println(s"Gagal: $err"); loop(state)

      case "7" =>
        val panenAktif = state.daftarPanen.filter(_.periodeId == state.periodeAktifId)
        if panenAktif.isEmpty then
          println("Belum ada data panen. Catat hasil panen dulu di menu 6.")
          loop(state)
        else
          panenAktif.foreach { p =>
            println(f"- [${p.id}] Lahan ${p.lahanId} | Total: ${p.jumlahKg}%.1f kg | Sisa: ${sisaStokPanen(state, p.id)}%.1f kg")
          }
          print("ID Panen yang dijual (misal PN-1): "); val pnId = readLine().trim
          print("Jumlah jual (kg): "); val kg = readLine().trim.toDoubleOption.getOrElse(0.0)
          print("Harga per kg (Rp): "); val hrg = readLine().trim.toDoubleOption.getOrElse(0.0)
          val j = Penjualan(s"JL-${state.daftarPenjualan.size + 1}", pnId, LocalDate.now(), kg, hrg)
          catatPenjualan(state, j) match
            case Right(next) => println("Penjualan berhasil dicatat."); loop(next)
            case Left(err)   => println(s"Gagal: $err"); loop(state)

      case "8" =>
        val panenKg  = totalPanenPeriode(state)
        val biayaRp  = totalBiayaPeriode(state)
        val omzetRp  = totalPendapatanPeriode(state)
        val labaRp   = labaBersihPeriode(state)
        val hpp      = hargaPokokPerKg(state)
        val estMusim = musimMenujuTarget(panenKg, state.targetPanenKg, panenKg)
        val (siapJual, cadangan) = hitungDistribusi(panenKg, 70.0)

        println("\n--- PERINGKAT PRODUKTIVITAS LAHAN ---")
        laporanLahan(state).foreach { case (l, prod, kat) =>
          println(f"- [${l.id}] ${l.nama} : $prod%.1f kg/Ha (${prod / 1000.0}%.2f ton/Ha) -> Kategori: $kat")
        }

        println("\n--- RINGKASAN PERIODE AKTIF ---")
        println(f"Total Panen      : $panenKg%.1f kg (Simulasi Distribusi 70:30 -> Jual: $siapJual%.1f kg, Simpan: $cadangan%.1f kg)")
        println(f"Total Biaya      : Rp$biayaRp%,.0f")
        println(f"Total Pendapatan : Rp$omzetRp%,.0f")
        println(f"Laba Bersih      : Rp$labaRp%,.0f")
        println(f"HPP per Kg       : Rp$hpp%,.0f / kg")
        println(s"Estimasi Musim Menuju Target (${state.targetPanenKg} kg): $estMusim musim lagi")
        loop(state)

      case "0" =>
        println("Program selesai.")

      case _ =>
        println("Pilihan tidak tersedia.")
        loop(state)

  @main def run(): Unit =
    loop(initialState)
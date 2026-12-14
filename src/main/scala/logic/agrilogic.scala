package logic

import model.*
import java.time.LocalDate
import scala.annotation.tailrec

object AgriLogic:

  // 1. Pure Function: Menghitung produktivitas tiap lahan (kg/ha)
  def hitungProduktivitas(hasilKg: Double, luasHa: Double): Double =
    if luasHa <= 0 then 0.0 else hasilKg / luasHa

  // 2. Pure Function + Conditional: Mengelompokkan lahan berdasarkan ton/ha
  def kategoriProduktivitas(tonPerHa: Double): KategoriProduktivitas =
    if tonPerHa >= 6.0 then KategoriProduktivitas.Tinggi
    else if tonPerHa >= 4.0 then KategoriProduktivitas.Sedang
    else KategoriProduktivitas.Rendah

  // 3. Pure Function: Menghitung laba bersih (hasil * harga - biaya)
  def labaBersih(hasilKg: Double, biayaRp: Double, hargaPerKg: Double): Double =
    (hasilKg * hargaPerKg) - biayaRp

  // 4. Pure Function: Membagi hasil panen untuk dijual & disimpan (Tuple: dijual, sisa)
  def hitungDistribusi(stokKg: Double, persenJual: Double): (Double, Double) =
    val p = math.max(0.0, math.min(100.0, persenJual))
    val dijual = stokKg * (p / 100.0)
    val sisa   = stokKg - dijual
    (dijual, sisa)

  // 5. Pure Function + Conditional: Merekomendasikan fasilitas penyimpanan
  def tentukanPenyimpanan(stokKg: Double): JenisGudang =
    if stokKg >= 2000 then JenisGudang.GudangUtama
    else JenisGudang.LumbungCadangan

  // 6. Tail Recursion (@tailrec): Menjumlahkan total hasil panen dari daftar
  @tailrec
  def totalHasil(daftarPanen: List[Panen], acc: Double = 0.0): Double =
    daftarPanen match
      case Nil          => acc
      case head :: tail => totalHasil(tail, acc + head.jumlahKg)

  // 7. Tail Recursion (@tailrec): Memproyeksikan jumlah musim menuju target panen
  @tailrec
  def musimMenujuTarget(stokSaatIni: Double, targetKg: Double, hasilPerMusim: Double, musim: Int = 0): Int =
    if hasilPerMusim <= 0 || stokSaatIni >= targetKg then musim
    else musimMenujuTarget(stokSaatIni + hasilPerMusim, targetKg, hasilPerMusim, musim + 1)

  // 8. Function Composition (andThen) + First-Class Function: Kebutuhan input + cadangan 10%
  private val tambahCadangan10Persen: Double => Double = jumlah => jumlah * 1.10 
  private val pupukDasar: Double => Double             = luasHa => luasHa * 250.0
  private val benihDasar: Double => Double             = luasHa => luasHa * 25.0

  val rencanaPupuk: Double => Double = pupukDasar.andThen(tambahCadangan10Persen)
  val rencanaBenih: Double => Double = benihDasar.andThen(tambahCadangan10Persen)

  // 9. Higher-Order Function (HOF) & Lambda: Menyaring & menghitung data secara generik
  def saring[A](data: List[A])(predikat: A => Boolean): List[A] =
    data.filter(predikat)

  def hitungSemua[A, B](data: List[A])(transformasi: A => B): List[B] =
    data.map(transformasi)

  // 10. Collection Chaining (sortBy -> map): Mengurutkan lahan dari yang paling produktif
  def laporanLahan(state: AppState): List[(Lahan, Double, KategoriProduktivitas)] =
    state.daftarLahan
      .map { lahan =>
        val panenLahan = saring(state.daftarPanen)(p => p.periodeId == state.periodeAktifId && p.lahanId == lahan.id)
        val kg         = totalHasil(panenLahan)
        val kgPerHa    = hitungProduktivitas(kg, lahan.luasHa)
        val kategori   = kategoriProduktivitas(kgPerHa / 1000.0) // konversi kg/ha ke ton/ha
        (lahan, kgPerHa, kategori)
      }
      .sortBy { case (_, kgPerHa, _) => -kgPerHa }

  // --- OPERASI STATE IMMUTABLE (CRUD & TRANSAKSI) ---

  def tambahLahan(state: AppState, lahan: Lahan): Either[String, AppState] =
    if lahan.nama.isBlank then Left("Nama lahan wajib diisi.")
    else if lahan.luasHa < 1 then Left("Luas lahan minimal 1 Ha.")
    else Right(state.copy(daftarLahan = state.daftarLahan :+ lahan))

  def ubahLahan(state: AppState, lahan: Lahan): Either[String, AppState] =
    if !state.daftarLahan.exists(_.id == lahan.id) then Left(s"Lahan ID '${lahan.id}' tidak ditemukan.")
    else if lahan.nama.isBlank then Left("Nama lahan wajib diisi.")
    else if lahan.luasHa < 1 then Left("Luas lahan minimal 1 Ha.")
    else Right(state.copy(daftarLahan = state.daftarLahan.map(existing => if existing.id == lahan.id then lahan else existing)))

  def hapusLahan(state: AppState, idLahan: String): Either[String, AppState] =
    if !state.daftarLahan.exists(_.id == idLahan) then Left(s"Lahan ID '$idLahan' tidak ditemukan.")
    else Right(state.copy(daftarLahan = state.daftarLahan.filterNot(_.id == idLahan)))

  def catatBiaya(state: AppState, biaya: Biaya): Either[String, AppState] =
    val lahanValid = biaya.lahanId.forall(id => state.daftarLahan.exists(_.id == id))
    val detailValid = biaya.detail match
      case KategoriBiaya.Pupuk(kg, harga) => kg >= 1 && harga >= 1
      case KategoriBiaya.TenagaKerja(hari, upah) => hari >= 1 && upah >= 1
      case KategoriBiaya.Perawatan(nominal) => nominal >= 1
    if !lahanValid then Left("ID Lahan tidak ditemukan.")
    else if !detailValid then Left("Nilai biaya dan kuantitas minimal 1.")
    else Right(state.copy(daftarBiaya = state.daftarBiaya :+ biaya))

  def biayaPerLahan(state: AppState, lahanId: String): Double =
    val biayaLahan = saring(state.daftarBiaya)(b => b.periodeId == state.periodeAktifId && b.lahanId.contains(lahanId))
    hitungSemua(biayaLahan)(_.hitungTotal).sum

  def catatPanen(state: AppState, panen: Panen): Either[String, AppState] =
    if panen.jumlahKg < 1 then Left("Jumlah panen harus lebih 1 kg.")
    else if !state.daftarLahan.exists(_.id == panen.lahanId) then Left("ID Lahan tidak valid.")
    else Right(state.copy(daftarPanen = state.daftarPanen :+ panen))

  def catatPanenDanDistribusi(
    state: AppState,
    panen: Panen,
    hargaPerKg: Double,
    penjualanId: String
  ): Either[String, AppState] =
    if hargaPerKg < 1 then Left("Harga per kg minimal 1.")
    else
      catatPanen(state, panen).flatMap { stateDenganPanen =>
        val (jumlahDistribusi, _) = hitungDistribusi(panen.jumlahKg, state.persenDistribusi)
        if jumlahDistribusi <= 0 then Right(stateDenganPanen)
        else
          catatPenjualan(
            stateDenganPanen,
            Penjualan(
              penjualanId,
              panen.id,
              panen.tanggalPanen,
              jumlahDistribusi,
              hargaPerKg,
              panen.qualityCode,
              "otomatis"
            )
          )
      }

  def sisaStokPanen(state: AppState, panenId: String): Double =
    val totalBatch = state.daftarPanen.find(_.id == panenId).map(_.jumlahKg).getOrElse(0.0)
    val terjual    = hitungSemua(saring(state.daftarPenjualan)(_.panenId == panenId))(_.jumlahKg).sum
    totalBatch - terjual

  def catatPenjualan(state: AppState, jual: Penjualan): Either[String, AppState] =
    val sisa = sisaStokPanen(state, jual.panenId)
    val qualityValid = state.daftarPanen.find(_.id == jual.panenId).exists(_.qualityCode == jual.qualityCode)
    if jual.jumlahKg < 1 || jual.hargaPerKg < 1 then Left("Jumlah dan harga per kg harus lebih dari 1.")
    else if !qualityValid then Left("Kualitas padi tidak sesuai dengan batch panen.")
    else if jual.jumlahKg > sisa then Left(s"Stok panen tidak cukup (sisa: $sisa kg).")
    else Right(state.copy(daftarPenjualan = state.daftarPenjualan :+ jual))

  def totalPanenPeriode(state: AppState): Double =
    totalHasil(saring(state.daftarPanen)(_.periodeId == state.periodeAktifId))

  def totalBiayaPeriode(state: AppState): Double =
    hitungSemua(saring(state.daftarBiaya)(_.periodeId == state.periodeAktifId))(_.hitungTotal).sum

  def totalPendapatanPeriode(state: AppState): Double =
    val panenIds = saring(state.daftarPanen)(_.periodeId == state.periodeAktifId).map(_.id).toSet
    hitungSemua(saring(state.daftarPenjualan)(j => panenIds.contains(j.panenId)))(_.nilaiPenjualan).sum

  def pendapatanPerLahan(state: AppState, lahanId: String): Double =
    val panenIds = saring(state.daftarPanen)(
      p => p.periodeId == state.periodeAktifId && p.lahanId == lahanId
    ).map(_.id).toSet
    hitungSemua(saring(state.daftarPenjualan)(j => panenIds.contains(j.panenId)))(_.nilaiPenjualan).sum

  def labaBersihPerLahan(state: AppState, lahanId: String): Double =
    pendapatanPerLahan(state, lahanId) - biayaPerLahan(state, lahanId)

  def labaBersihPeriode(state: AppState): Double =
    totalPendapatanPeriode(state) - totalBiayaPeriode(state)

  def hargaPokokPerKg(state: AppState): Double =
    val kg = totalPanenPeriode(state)
    if kg <= 0 then 0.0 else totalBiayaPeriode(state) / kg